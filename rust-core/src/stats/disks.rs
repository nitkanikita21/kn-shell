//! Space of the mounted block devices and throughput of the physical disks.

use std::collections::HashMap;
use std::ffi::CString;
use std::os::unix::ffi::OsStrExt;
use std::path::{Path, PathBuf};
use std::sync::OnceLock;
use std::time::{Duration, Instant};

use super::{file_name, list_dir, read_text, start_poller};
use crate::{publish_disks, DiskIo, DiskStats, Filesystem};

/// How often the space of the filesystems is asked again; it changes slowly.
const SPACE_POLL: Duration = Duration::from_secs(10);
/// `/proc/diskstats` counts sectors of this size whatever the disk uses.
const SECTOR_BYTES: u64 = 512;

#[derive(Clone, Copy)]
pub struct Space {
    pub total: u64,
    pub used: u64,
    pub available: u64,
}

fn statvfs(path: &Path) -> Option<Space> {
    let path = CString::new(path.as_os_str().as_bytes()).ok()?;
    let mut stats = std::mem::MaybeUninit::<libc::statvfs>::uninit();
    // SAFETY: `path` is a C string and `stats` is read only after the call succeeded.
    let stats = unsafe {
        if libc::statvfs(path.as_ptr(), stats.as_mut_ptr()) != 0 {
            return None;
        }
        stats.assume_init()
    };
    let block = stats.f_frsize as u64;
    Some(Space {
        total: stats.f_blocks as u64 * block,
        used: (stats.f_blocks as u64).saturating_sub(stats.f_bfree as u64) * block,
        available: stats.f_bavail as u64 * block,
    })
}

struct Mount {
    device: String,
    mount_point: String,
    fs_type: String,
}

/// The kernel writes spaces and a few other characters of a path as `\040`.
fn unescape(path: &str) -> String {
    let bytes = path.as_bytes();
    let mut out = Vec::with_capacity(bytes.len());
    let mut at = 0;
    while at < bytes.len() {
        let code = (bytes[at] == b'\\')
            .then(|| bytes.get(at + 1..at + 4))
            .flatten()
            .and_then(|digits| std::str::from_utf8(digits).ok())
            .and_then(|digits| u8::from_str_radix(digits, 8).ok());
        match code {
            Some(code) => {
                out.push(code);
                at += 4;
            }
            None => {
                out.push(bytes[at]);
                at += 1;
            }
        }
    }
    String::from_utf8_lossy(&out).into_owned()
}

/// The filesystems on block devices, one per device: the subvolumes and bind mounts of a device
/// share its space, and the one with the shortest path stands for them. Images mounted through a
/// loop device are left out.
fn parse_mounts(mounts: &str) -> Vec<Mount> {
    let mut by_device: HashMap<String, Mount> = HashMap::new();
    for line in mounts.lines() {
        let mut fields = line.split_whitespace();
        let (Some(device), Some(mount_point), Some(fs_type)) = (fields.next(), fields.next(), fields.next()) else {
            continue;
        };
        if !device.starts_with("/dev/") || device.starts_with("/dev/loop") || fs_type == "squashfs" {
            continue;
        }
        let mount = Mount {
            device: unescape(device),
            mount_point: unescape(mount_point),
            fs_type: fs_type.to_string(),
        };
        match by_device.get(&mount.device) {
            Some(known) if known.mount_point.len() <= mount.mount_point.len() => {}
            _ => {
                by_device.insert(mount.device.clone(), mount);
            }
        }
    }
    let mut mounts: Vec<Mount> = by_device.into_values().collect();
    mounts.sort_by(|a, b| a.mount_point.cmp(&b.mount_point));
    mounts
}

/// Bytes read and written since boot, by device name.
fn parse_diskstats(text: &str) -> HashMap<String, (u64, u64)> {
    text.lines()
        .filter_map(|line| {
            let fields: Vec<&str> = line.split_whitespace().collect();
            let name = fields.get(2)?;
            let read: u64 = fields.get(5)?.parse().ok()?;
            let written: u64 = fields.get(9)?.parse().ok()?;
            Some((name.to_string(), (read * SECTOR_BYTES, written * SECTOR_BYTES)))
        })
        .collect()
}

pub struct DiskSampler {
    root: PathBuf,
    space: fn(&Path) -> Option<Space>,
    filesystems: Vec<Filesystem>,
    space_read_at: Option<Instant>,
    previous: Option<(Instant, HashMap<String, (u64, u64)>)>,
}

impl DiskSampler {
    pub fn new(root: impl Into<PathBuf>) -> Self {
        Self::with_space(root, statvfs)
    }

    /// With another source of the space of a mount point than `statvfs`.
    pub fn with_space(root: impl Into<PathBuf>, space: fn(&Path) -> Option<Space>) -> Self {
        Self {
            root: root.into(),
            space,
            filesystems: Vec::new(),
            space_read_at: None,
            previous: None,
        }
    }

    /// Rates are measured since the previous call; the first call has none.
    pub fn sample(&mut self, now: Instant) -> DiskStats {
        if self.space_read_at.is_none_or(|at| now.duration_since(at) >= SPACE_POLL) {
            self.filesystems = self.read_filesystems();
            self.space_read_at = Some(now);
        }
        DiskStats {
            filesystems: self.filesystems.clone(),
            disks: self.read_io(now),
        }
    }

    fn read_filesystems(&self) -> Vec<Filesystem> {
        let mounts = read_text(self.root.join("proc/self/mounts")).unwrap_or_default();
        parse_mounts(&mounts)
            .into_iter()
            .map(|mount| {
                let space = (self.space)(Path::new(&mount.mount_point));
                Filesystem {
                    device: mount.device,
                    mount_point: mount.mount_point,
                    fs_type: mount.fs_type,
                    total_bytes: space.map(|space| space.total),
                    used_bytes: space.map(|space| space.used),
                    available_bytes: space.map(|space| space.available),
                }
            })
            .collect()
    }

    fn read_io(&mut self, now: Instant) -> Vec<DiskIo> {
        let current = read_text(self.root.join("proc/diskstats"))
            .map(|text| parse_diskstats(&text))
            .unwrap_or_default();

        // Only a disk with hardware behind it has `device`: partitions, loop, zram and device
        // mapper nodes would count the same bytes again.
        let disks = list_dir(self.root.join("sys/block"))
            .into_iter()
            .filter(|block| block.join("device").exists())
            .map(|block| {
                let name = file_name(&block);
                let rate = self.previous.as_ref().and_then(|(at, previous)| {
                    let seconds = now.duration_since(*at).as_secs_f64();
                    let (read, written) = current.get(&name)?;
                    let (read_before, written_before) = previous.get(&name)?;
                    let per_second = |bytes: u64| (bytes as f64 / seconds) as u64;
                    (seconds > 0.0).then(|| {
                        (
                            per_second(read.saturating_sub(*read_before)),
                            per_second(written.saturating_sub(*written_before)),
                        )
                    })
                });
                DiskIo {
                    read_bytes_per_sec: rate.map(|(read, _)| read),
                    write_bytes_per_sec: rate.map(|(_, written)| written),
                    name,
                }
            })
            .collect();

        self.previous = Some((now, current));
        disks
    }
}

pub(crate) fn ensure_started() {
    static STARTED: OnceLock<()> = OnceLock::new();
    start_poller(
        &STARTED,
        &crate::listeners::DISKS,
        "kn-disks",
        || DiskSampler::new("/"),
        Some(|sampler: &mut DiskSampler, now| {
            sampler.sample(now);
        }),
        |sampler, now| publish_disks(sampler.sample(now)),
    );
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::stats::fixture::Fixture;

    fn space(path: &Path) -> Option<Space> {
        (path != Path::new("/mnt/broken")).then_some(Space { total: 100, used: 60, available: 30 })
    }

    #[test]
    fn one_filesystem_per_block_device() {
        let tree = Fixture::new();
        tree.file(
            "proc/self/mounts",
            "proc /proc proc rw 0 0\n\
             /dev/nvme0n1p3 /home btrfs rw 0 0\n\
             /dev/nvme0n1p3 / btrfs rw 0 0\n\
             tmpfs /tmp tmpfs rw 0 0\n\
             /dev/loop0 /snap/x squashfs ro 0 0\n\
             /dev/sdb1 /mnt/my\\040games ext4 rw 0 0\n\
             /dev/sdc1 /mnt/broken ext4 rw 0 0\n\
             server:/share /mnt/nfs nfs rw 0 0\n",
        );
        let stats = DiskSampler::with_space(tree.root(), space).sample(Instant::now());

        let mounts: Vec<&str> = stats.filesystems.iter().map(|fs| fs.mount_point.as_str()).collect();
        assert_eq!(mounts, ["/", "/mnt/broken", "/mnt/my games"]);
        assert_eq!(stats.filesystems[0].used_bytes, Some(60));
        assert_eq!(stats.filesystems[0].available_bytes, Some(30));
        assert_eq!(stats.filesystems[1].total_bytes, None);
    }

    #[test]
    fn rates_of_physical_disks_only() {
        let tree = Fixture::new();
        tree.file("sys/block/sda/device/model", "disk")
            .file("sys/block/zram0/size", "1")
            .file("proc/diskstats", "8 0 sda 1 0 1000 0 1 0 2000 0\n8 1 sda1 1 0 1000 0 1 0 2000 0\n");
        let mut sampler = DiskSampler::with_space(tree.root(), space);
        let start = Instant::now();

        let first = sampler.sample(start);
        assert_eq!(first.disks.len(), 1);
        assert_eq!(first.disks[0].name, "sda");
        assert_eq!(first.disks[0].read_bytes_per_sec, None);

        tree.file("proc/diskstats", "8 0 sda 2 0 5000 0 1 0 2000 0\n");
        let second = sampler.sample(start + Duration::from_secs(2));
        assert_eq!(second.disks[0].read_bytes_per_sec, Some(4000 * 512 / 2));
        assert_eq!(second.disks[0].write_bytes_per_sec, Some(0));
    }

    #[test]
    fn space_is_read_less_often_than_the_rates() {
        let tree = Fixture::new();
        tree.file("proc/self/mounts", "/dev/sda1 / ext4 rw 0 0\n");
        let mut sampler = DiskSampler::with_space(tree.root(), space);
        let start = Instant::now();
        sampler.sample(start);

        tree.file("proc/self/mounts", "/dev/sda1 / ext4 rw 0 0\n/dev/sdb1 /mnt ext4 rw 0 0\n");
        assert_eq!(sampler.sample(start + Duration::from_secs(9)).filesystems.len(), 1);
        assert_eq!(sampler.sample(start + Duration::from_secs(10)).filesystems.len(), 2);
    }
}
