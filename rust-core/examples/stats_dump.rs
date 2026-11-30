//! Prints what the statistics services read on this machine, to compare with `free`, `df`,
//! `sensors` and `nvidia-smi`.
//!
//! ```sh
//! cargo run --example stats_dump
//! ```

use std::path::Path;
use std::thread::sleep;
use std::time::{Duration, Instant};

use kn_shell_core::stats::{cpu::CpuSampler, disks::DiskSampler, gpu::GpuSampler, memory, sensors};

fn main() {
    let root = Path::new("/");
    let mut cpu = CpuSampler::new(root);
    let mut disks = DiskSampler::new(root);
    let mut gpus = GpuSampler::new(root);

    // Rates need two samples.
    cpu.sample();
    disks.sample(Instant::now());
    gpus.sample(Instant::now());
    sleep(Duration::from_secs(1));

    println!("{:#?}", cpu.sample());
    println!("{:#?}", memory::sample(root));
    println!("{:#?}", gpus.sample(Instant::now()));
    println!("{:#?}", disks.sample(Instant::now()));
    println!("{:#?}", sensors::sample(root));
}
