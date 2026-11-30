//! Device names from the `pci.ids` database.

use std::fs;
use std::path::Path;

const DATABASES: [&str; 3] = ["usr/share/hwdata/pci.ids", "usr/share/misc/pci.ids", "usr/share/pci.ids"];

/// A vendor starts a line, its devices follow indented by one tab and their subsystems by two.
fn find(database: &str, vendor: u16, device: u16) -> Option<String> {
    let vendor = format!("{vendor:04x}  ");
    let device = format!("\t{device:04x}  ");
    database
        .lines()
        .skip_while(|line| !line.starts_with(&vendor))
        .skip(1)
        .take_while(|line| line.starts_with(['\t', '#']) || line.is_empty())
        .find_map(|line| line.strip_prefix(&device))
        .map(|name| {
            // `AD107 [GeForce RTX 4060]`: the name people know is the one in brackets.
            match (name.find('['), name.rfind(']')) {
                (Some(open), Some(close)) if open < close => name[open + 1..close].to_string(),
                _ => name.to_string(),
            }
        })
}

pub(super) fn device_name(root: &Path, vendor: u16, device: u16) -> Option<String> {
    let database = DATABASES.iter().find_map(|path| fs::read(root.join(path)).ok())?;
    find(&String::from_utf8_lossy(&database), vendor, device)
}

#[cfg(test)]
mod tests {
    use super::*;

    const DATABASE: &str = "# comment\n1002  AMD\n\t73bf  Navi 21 [Radeon RX 6800]\n\t\t1002 0e3a  Sub\n\
                            # another\n\t164e  Raphael\n8086  Intel\n\t9a49  TigerLake [Iris Xe Graphics]\n";

    #[test]
    fn finds_a_device_of_its_vendor() {
        assert_eq!(find(DATABASE, 0x1002, 0x73bf).as_deref(), Some("Radeon RX 6800"));
        assert_eq!(find(DATABASE, 0x1002, 0x164e).as_deref(), Some("Raphael"));
        assert_eq!(find(DATABASE, 0x8086, 0x9a49).as_deref(), Some("Iris Xe Graphics"));
    }

    #[test]
    fn does_not_take_a_device_of_another_vendor() {
        assert_eq!(find(DATABASE, 0x1002, 0x9a49), None);
    }
}
