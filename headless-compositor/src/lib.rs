//! A headless Wayland compositor with just enough protocol for a GTK 4 client to map its windows
//! and keep its frame clock running.
//!
//! Nothing is ever drawn: buffers are released as soon as they are committed, because the client
//! renders its own screenshots. What the client does need from a compositor is the handshake
//! (globals, `configure`) and a steady stream of `wl_callback.done` frame events. Without them GTK
//! freezes after the first frame and nothing recomposes or lays out. `linux-dmabuf` (see [`dmabuf`])
//! is what lets it render on the GPU.
//!
//! There is no pointer: the client is driven through its inspector. The one input device is a virtual
//! keyboard (see [`keyboard`]), pressed through the control socket [`Compositor::keys_socket`].

use std::io;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Arc, Mutex};
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use wayland_protocols::wp::linux_dmabuf::zv1::server::zwp_linux_dmabuf_v1::ZwpLinuxDmabufV1;
use wayland_protocols::xdg::shell::server::xdg_popup::{self, XdgPopup};
use wayland_protocols::xdg::shell::server::xdg_positioner::{self, XdgPositioner};
use wayland_protocols::xdg::shell::server::xdg_surface::{self, XdgSurface};
use wayland_protocols::xdg::shell::server::xdg_toplevel::{self, XdgToplevel};
use wayland_protocols::xdg::shell::server::xdg_wm_base::{self, XdgWmBase};
use wayland_server::protocol::wl_buffer::WlBuffer;
use wayland_server::protocol::wl_callback::WlCallback;
use wayland_server::protocol::wl_compositor::{self, WlCompositor};
use wayland_server::protocol::wl_data_device::WlDataDevice;
use wayland_server::protocol::wl_data_device_manager::{self, WlDataDeviceManager};
use wayland_server::protocol::wl_data_source::WlDataSource;
use wayland_server::protocol::wl_keyboard::WlKeyboard;
use wayland_server::protocol::wl_output::{self, WlOutput};
use wayland_server::protocol::wl_pointer::WlPointer;
use wayland_server::protocol::wl_region::WlRegion;
use wayland_server::protocol::wl_seat::{self, WlSeat};
use wayland_server::protocol::wl_shm::{self, WlShm};
use wayland_server::protocol::wl_shm_pool::{self, WlShmPool};
use wayland_server::protocol::wl_subcompositor::{self, WlSubcompositor};
use wayland_server::protocol::wl_subsurface::WlSubsurface;
use wayland_server::protocol::wl_surface::{self, WlSurface};
use wayland_server::protocol::wl_touch::WlTouch;
use wayland_server::backend::ClientId;
use wayland_server::{Client, DataInit, Dispatch, Display, DisplayHandle, GlobalDispatch, ListeningSocket, New, Resource};

mod dmabuf;
mod keyboard;

/// Size of the single virtual monitor.
const OUTPUT_WIDTH: i32 = 1920;
const OUTPUT_HEIGHT: i32 = 1080;

/// How often pending frame callbacks are answered; the client renders at most this fast.
const FRAME_INTERVAL: Duration = Duration::from_millis(16);
/// How often client requests are read while idle.
const POLL_INTERVAL: Duration = Duration::from_millis(4);

/// A running compositor. Dropping it disconnects the clients and removes the socket.
pub struct Compositor {
    socket_name: String,
    keys_socket: PathBuf,
    stop: Arc<AtomicBool>,
    thread: Option<JoinHandle<()>>,
}

impl Compositor {
    /// Listens on `$XDG_RUNTIME_DIR/<socket_name>` and serves clients on a background thread.
    /// The socket accepts connections as soon as this returns.
    pub fn start(socket_name: &str) -> io::Result<Self> {
        Self::start_scaled(socket_name, 1)
    }

    /// Like [`Compositor::start`], with an output that has `scale` pixels for each logical one:
    /// clients draw everything that many times larger.
    pub fn start_scaled(socket_name: &str, scale: i32) -> io::Result<Self> {
        let display = Display::<State>::new().map_err(io::Error::other)?;
        let socket = ListeningSocket::bind(socket_name).map_err(io::Error::other)?;
        let state = State { dmabuf: dmabuf::Dmabuf::detect(), scale: scale.max(1), ..State::default() };
        create_globals(&display.handle(), &state);
        // `ListeningSocket::bind` has already required the runtime directory.
        let runtime = std::env::var_os("XDG_RUNTIME_DIR").map(PathBuf::from).unwrap_or_default();
        let keys_socket = runtime.join(format!("{socket_name}.keys"));
        let control = keyboard::Control::bind(&keys_socket)?;

        let stop = Arc::new(AtomicBool::new(false));
        let stop_flag = stop.clone();
        let thread = thread::Builder::new()
            .name("headless-compositor".to_owned())
            .spawn(move || serve(display, socket, control, state, &stop_flag))?;

        Ok(Self { socket_name: socket_name.to_owned(), keys_socket, stop, thread: Some(thread) })
    }

    /// The value clients need in `WAYLAND_DISPLAY`.
    pub fn socket_name(&self) -> &str {
        &self.socket_name
    }

    /// The control socket of the virtual keyboard: send `key <Name> [shift] [ctrl] [alt] [super]` or
    /// `type <text>` lines, each answered with `ok` or `error: …`.
    pub fn keys_socket(&self) -> &Path {
        &self.keys_socket
    }
}

impl Drop for Compositor {
    fn drop(&mut self) {
        self.stop.store(true, Ordering::Relaxed);
        if let Some(thread) = self.thread.take() {
            // A panic on the compositor thread has already been reported by the panic hook.
            let _ = thread.join();
        }
    }
}

fn serve(
    mut display: Display<State>,
    socket: ListeningSocket,
    mut control: keyboard::Control,
    mut state: State,
    stop: &AtomicBool,
) {
    let started = Instant::now();
    let mut last_frame = Instant::now();

    while !stop.load(Ordering::Relaxed) {
        loop {
            match socket.accept() {
                Ok(Some(stream)) => {
                    if let Err(error) = display.handle().insert_client(stream, Arc::new(())) {
                        eprintln!("[compositor] cannot add a client: {error}");
                    }
                }
                Ok(None) => break,
                Err(error) => {
                    eprintln!("[compositor] accept failed: {error}");
                    break;
                }
            }
        }
        if let Err(error) = display.dispatch_clients(&mut state) {
            eprintln!("[compositor] dispatch failed: {error}");
        }
        if last_frame.elapsed() >= FRAME_INTERVAL {
            last_frame = Instant::now();
            let time = started.elapsed().as_millis() as u32;
            for callback in state.frames.drain(..) {
                callback.done(time);
            }
        }
        let time = started.elapsed().as_millis() as u32;
        let answers: Vec<_> = control
            .receive()
            .into_iter()
            .map(|(client, line)| {
                let result = keyboard::parse_command(&line)
                    .and_then(|strokes| strokes.into_iter().try_for_each(|stroke| state.keyboard.press(stroke, time)));
                (client, result)
            })
            .collect();
        if let Err(error) = display.flush_clients() {
            eprintln!("[compositor] flush failed: {error}");
        }
        // Answered after the flush: the events have left by the time the caller reads `ok`.
        for (client, result) in answers {
            control.answer(client, result);
        }
        thread::sleep(POLL_INTERVAL);
    }
}

fn create_globals(handle: &DisplayHandle, state: &State) {
    if state.dmabuf.is_some() {
        handle.create_global::<State, ZwpLinuxDmabufV1, ()>(dmabuf::VERSION, ());
    }
    // Version 6 tells a surface the scale to draw at.
    handle.create_global::<State, WlCompositor, ()>(6, ());
    handle.create_global::<State, WlSubcompositor, ()>(1, ());
    handle.create_global::<State, WlShm, ()>(1, ());
    handle.create_global::<State, WlOutput, ()>(4, ());
    handle.create_global::<State, WlSeat, ()>(5, ());
    handle.create_global::<State, WlDataDeviceManager, ()>(3, ());
    handle.create_global::<State, XdgWmBase, ()>(3, ());
}

#[derive(Default)]
struct State {
    /// GPU support offered to clients; `None` on a machine without a render node.
    dmabuf: Option<dmabuf::Dmabuf>,
    /// Frame callbacks of committed surfaces, answered on the next frame tick.
    frames: Vec<WlCallback>,
    /// Pixels of the output for each logical one; 0 in a state that was never started counts as 1.
    scale: i32,
    serial: u32,
    keyboard: keyboard::Keyboard,
}

impl State {
    fn next_serial(&mut self) -> u32 {
        self.serial = self.serial.wrapping_add(1);
        self.serial
    }
}

#[derive(Default)]
struct Surface {
    pending: Mutex<Pending>,
}

/// State a surface accumulates between two commits, plus the role it was given.
#[derive(Default)]
struct Pending {
    buffer: Option<WlBuffer>,
    frames: Vec<WlCallback>,
    /// A role that still waits for its first `configure`.
    unconfigured: Option<Role>,
    /// Whether this is a window (not a popup), which gets the keyboard once it shows a picture.
    window: bool,
}

enum Role {
    Toplevel(XdgSurface, XdgToplevel),
    Popup(XdgSurface, XdgPopup, Placement),
}

/// Where a popup goes relative to its parent, as asked by its positioner.
#[derive(Default, Clone, Copy)]
struct Placement {
    x: i32,
    y: i32,
    width: i32,
    height: i32,
}

#[derive(Default)]
struct Positioner(Mutex<PositionerState>);

#[derive(Default, Clone, Copy)]
struct PositionerState {
    size: (i32, i32),
    anchor: (i32, i32, i32, i32),
    offset: (i32, i32),
    /// The point of the anchor rectangle the popup hangs on: -1, 0 or 1 across and down.
    point: (i32, i32),
    /// Which way the popup grows from that point: -1, 0 or 1 across and down.
    gravity: (i32, i32),
}

impl Positioner {
    /// Where the popup asked to be. There is no screen edge to keep it inside, so the constraint
    /// adjustments of the positioner are ignored.
    fn placement(&self) -> Placement {
        self.0.lock().expect("positioner lock").placement()
    }
}

impl PositionerState {
    fn placement(&self) -> Placement {
        let (x, y, width, height) = self.anchor;
        let along = |start: i32, length: i32, side: i32| start + length * (side + 1) / 2;
        // Growing right or down starts at the point, left or up ends there.
        let from = |point: i32, size: i32, side: i32| point - size * (1 - side) / 2;
        Placement {
            x: from(along(x, width, self.point.0), self.size.0, self.gravity.0) + self.offset.0,
            y: from(along(y, height, self.point.1), self.size.1, self.gravity.1) + self.offset.1,
            width: self.size.0,
            height: self.size.1,
        }
    }
}

/// An anchor or a gravity as its direction across and down, from its protocol number.
fn direction(value: u32) -> (i32, i32) {
    // none, top, bottom, left, right, top_left, bottom_left, top_right, bottom_right
    const DIRECTIONS: [(i32, i32); 9] =
        [(0, 0), (0, -1), (0, 1), (-1, 0), (1, 0), (-1, -1), (-1, 1), (1, -1), (1, 1)];
    DIRECTIONS.get(value as usize).copied().unwrap_or_default()
}

/// The surface an `xdg_surface` was created for.
type XdgData = WlSurface;

impl Dispatch<WlSurface, Surface> for State {
    fn destroyed(state: &mut Self, _: ClientId, resource: &WlSurface, _: &Surface) {
        state.keyboard.forget(resource);
    }

    fn request(
        state: &mut Self,
        _: &Client,
        resource: &WlSurface,
        request: wl_surface::Request,
        surface: &Surface,
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        let mut pending = surface.pending.lock().expect("surface lock");
        match request {
            wl_surface::Request::Attach { buffer, .. } => pending.buffer = buffer,
            wl_surface::Request::Frame { callback } => pending.frames.push(data_init.init(callback, ())),
            wl_surface::Request::Commit => {
                if let Some(buffer) = pending.buffer.take() {
                    // The pixels are never read, so the client can reuse the buffer right away.
                    buffer.release();
                    if pending.window {
                        state.keyboard.window_mapped(resource);
                    }
                }
                state.frames.append(&mut pending.frames);
                match pending.unconfigured.take() {
                    Some(Role::Toplevel(xdg_surface, toplevel)) => {
                        // 0x0 lets the client pick its own default size.
                        let activated = (xdg_toplevel::State::Activated as u32).to_ne_bytes().to_vec();
                        toplevel.configure(0, 0, activated);
                        xdg_surface.configure(state.next_serial());
                    }
                    Some(Role::Popup(xdg_surface, popup, place)) => {
                        popup.configure(place.x, place.y, place.width, place.height);
                        xdg_surface.configure(state.next_serial());
                    }
                    None => {}
                }
            }
            _ => {}
        }
    }
}

impl Dispatch<XdgSurface, XdgData> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        xdg: &XdgSurface,
        request: xdg_surface::Request,
        surface: &XdgData,
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        let role = match request {
            xdg_surface::Request::GetToplevel { id } => Role::Toplevel(xdg.clone(), data_init.init(id, ())),
            xdg_surface::Request::GetPopup { id, positioner, .. } => {
                let place = positioner.data::<Positioner>().map(Positioner::placement).unwrap_or_default();
                Role::Popup(xdg.clone(), data_init.init(id, xdg.clone()), place)
            }
            _ => return,
        };
        if let Some(data) = surface.data::<Surface>() {
            let mut pending = data.pending.lock().expect("surface lock");
            pending.window = matches!(role, Role::Toplevel(..));
            pending.unconfigured = Some(role);
        }
    }
}

/// A popup keeps its `xdg_surface` to answer repositioning requests.
impl Dispatch<XdgPopup, XdgSurface> for State {
    fn destroyed(state: &mut Self, _: ClientId, _: &XdgPopup, xdg: &XdgSurface) {
        if let Some(surface) = xdg.data::<XdgData>() {
            state.keyboard.release(surface);
        }
    }

    fn request(
        state: &mut Self,
        _: &Client,
        popup: &XdgPopup,
        request: xdg_popup::Request,
        xdg: &XdgSurface,
        _: &DisplayHandle,
        _: &mut DataInit<'_, Self>,
    ) {
        if let xdg_popup::Request::Grab { .. } = request {
            if let Some(surface) = xdg.data::<XdgData>() {
                state.keyboard.grab(surface);
            }
        } else if let xdg_popup::Request::Reposition { positioner, token } = request {
            let place = positioner.data::<Positioner>().map(Positioner::placement).unwrap_or_default();
            popup.repositioned(token);
            popup.configure(place.x, place.y, place.width, place.height);
            xdg.configure(state.next_serial());
        }
    }
}

impl Dispatch<XdgPositioner, Positioner> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &XdgPositioner,
        request: xdg_positioner::Request,
        positioner: &Positioner,
        _: &DisplayHandle,
        _: &mut DataInit<'_, Self>,
    ) {
        let mut state = positioner.0.lock().expect("positioner lock");
        match request {
            xdg_positioner::Request::SetSize { width, height } => state.size = (width, height),
            xdg_positioner::Request::SetAnchorRect { x, y, width, height } => state.anchor = (x, y, width, height),
            xdg_positioner::Request::SetOffset { x, y } => state.offset = (x, y),
            xdg_positioner::Request::SetAnchor { anchor } => state.point = direction(anchor.into()),
            xdg_positioner::Request::SetGravity { gravity } => state.gravity = direction(gravity.into()),
            _ => {}
        }
    }
}

impl Dispatch<XdgWmBase, ()> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &XdgWmBase,
        request: xdg_wm_base::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        match request {
            xdg_wm_base::Request::CreatePositioner { id } => {
                data_init.init(id, Positioner::default());
            }
            xdg_wm_base::Request::GetXdgSurface { id, surface } => {
                data_init.init(id, surface);
            }
            _ => {}
        }
    }
}

impl Dispatch<WlCompositor, ()> for State {
    fn request(
        state: &mut Self,
        _: &Client,
        _: &WlCompositor,
        request: wl_compositor::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        match request {
            wl_compositor::Request::CreateSurface { id } => {
                let surface = data_init.init(id, Surface::default());
                if surface.version() >= 6 {
                    surface.preferred_buffer_scale(state.scale.max(1));
                }
            }
            wl_compositor::Request::CreateRegion { id } => {
                data_init.init(id, ());
            }
            _ => {}
        }
    }
}

impl Dispatch<WlSubcompositor, ()> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &WlSubcompositor,
        request: wl_subcompositor::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        if let wl_subcompositor::Request::GetSubsurface { id, .. } = request {
            data_init.init(id, ());
        }
    }
}

impl Dispatch<WlShm, ()> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &WlShm,
        request: wl_shm::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        // The pool's file descriptor is dropped here: the memory is never mapped.
        if let wl_shm::Request::CreatePool { id, .. } = request {
            data_init.init(id, ());
        }
    }
}

impl Dispatch<WlShmPool, ()> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &WlShmPool,
        request: wl_shm_pool::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        if let wl_shm_pool::Request::CreateBuffer { id, .. } = request {
            data_init.init(id, ());
        }
    }
}

impl Dispatch<WlSeat, ()> for State {
    fn request(
        state: &mut Self,
        _: &Client,
        _: &WlSeat,
        request: wl_seat::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        match request {
            wl_seat::Request::GetPointer { id } => {
                data_init.init(id, ());
            }
            wl_seat::Request::GetKeyboard { id } => {
                let device = data_init.init(id, ());
                state.keyboard.add_device(device);
            }
            wl_seat::Request::GetTouch { id } => {
                data_init.init(id, ());
            }
            _ => {}
        }
    }
}

impl Dispatch<WlDataDeviceManager, ()> for State {
    fn request(
        _: &mut Self,
        _: &Client,
        _: &WlDataDeviceManager,
        request: wl_data_device_manager::Request,
        _: &(),
        _: &DisplayHandle,
        data_init: &mut DataInit<'_, Self>,
    ) {
        match request {
            wl_data_device_manager::Request::CreateDataSource { id } => {
                data_init.init(id, ());
            }
            wl_data_device_manager::Request::GetDataDevice { id, .. } => {
                data_init.init(id, ());
            }
            _ => {}
        }
    }
}

/// Interfaces whose requests need no reaction (destructors are handled by the library).
macro_rules! ignore_requests {
    ($($interface:ty),* $(,)?) => {$(
        impl Dispatch<$interface, ()> for State {
            fn request(
                _: &mut Self,
                _: &Client,
                _: &$interface,
                _: <$interface as Resource>::Request,
                _: &(),
                _: &DisplayHandle,
                _: &mut DataInit<'_, Self>,
            ) {
            }
        }
    )*};
}

ignore_requests!(
    WlBuffer, WlCallback, WlDataDevice, WlDataSource, WlKeyboard, WlOutput, WlPointer, WlRegion, WlSubsurface,
    WlTouch, XdgToplevel,
);

/// Globals that only need their object to be created on bind.
macro_rules! plain_global {
    ($($interface:ty),* $(,)?) => {$(
        impl GlobalDispatch<$interface, ()> for State {
            fn bind(
                _: &mut Self,
                _: &DisplayHandle,
                _: &Client,
                resource: New<$interface>,
                _: &(),
                data_init: &mut DataInit<'_, Self>,
            ) {
                data_init.init(resource, ());
            }
        }
    )*};
}

plain_global!(WlCompositor, WlSubcompositor, WlDataDeviceManager, XdgWmBase);

impl GlobalDispatch<WlShm, ()> for State {
    fn bind(_: &mut Self, _: &DisplayHandle, _: &Client, resource: New<WlShm>, _: &(), data_init: &mut DataInit<'_, Self>) {
        let shm = data_init.init(resource, ());
        shm.format(wl_shm::Format::Argb8888);
        shm.format(wl_shm::Format::Xrgb8888);
    }
}

impl GlobalDispatch<WlSeat, ()> for State {
    fn bind(_: &mut Self, _: &DisplayHandle, _: &Client, resource: New<WlSeat>, _: &(), data_init: &mut DataInit<'_, Self>) {
        let seat = data_init.init(resource, ());
        seat.capabilities(wl_seat::Capability::Keyboard);
        if seat.version() >= 2 {
            seat.name("headless".to_owned());
        }
    }
}

impl GlobalDispatch<WlOutput, ()> for State {
    fn bind(state: &mut Self, _: &DisplayHandle, _: &Client, resource: New<WlOutput>, _: &(), data_init: &mut DataInit<'_, Self>) {
        let scale = state.scale.max(1);
        let output = data_init.init(resource, ());
        output.geometry(
            0,
            0,
            508,
            286,
            wl_output::Subpixel::Unknown,
            "headless-compositor".to_owned(),
            "headless".to_owned(),
            wl_output::Transform::Normal,
        );
        // The mode is in the output's own pixels.
        output.mode(wl_output::Mode::Current, OUTPUT_WIDTH * scale, OUTPUT_HEIGHT * scale, 60_000);
        if output.version() >= 4 {
            output.name("HEADLESS-1".to_owned());
        }
        if output.version() >= 2 {
            output.scale(scale);
            output.done();
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;

    fn place(point: u32, gravity: u32) -> (i32, i32) {
        let state = PositionerState {
            size: (100, 40),
            anchor: (10, 20, 30, 10),
            offset: (1, 2),
            point: direction(point),
            gravity: direction(gravity),
        };
        let placement = state.placement();
        (placement.x, placement.y)
    }

    #[test]
    fn a_popup_hangs_where_its_anchor_and_gravity_say() {
        // Below, starts aligned: the bottom left corner, growing down and right.
        assert_eq!(place(6, 8), (11, 32));
        // Below, centred.
        assert_eq!(place(2, 2), (-24, 32));
        // Above, ends aligned: the top right corner, growing up and left.
        assert_eq!(place(7, 5), (-59, -18));
        // To the right, centred.
        assert_eq!(place(4, 4), (41, 7));
    }
}
