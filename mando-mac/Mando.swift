// Mando de la tele para Mac, con el aspecto de la Calculadora. Habla con la tele por adb.
// La IP se lee de ../.tv-ip (no se sube a git); si la tele cambia de IP, la busca y corrige el archivo.
import SwiftUI
import AppKit

// MARK: - Teclas y destinos

/// Códigos del receptor de infrarrojos de la tele (Linux input), comprobados en la Mi TV P1.
enum Key: Int {
    case ok = 28, home = 102, up = 103, left = 105, right = 106, down = 108
    case mute = 113, volumeDown = 114, volumeUp = 115
    case menu = 139, back = 158, playPause = 164, rewind = 168, forward = 159
}

enum Target {
    case youtube, ps5, tv, wii

    var command: String {
        switch self {
        case .youtube: return "am start -n com.google.android.youtube.tv/com.google.android.apps.youtube.tv.activity.ShellActivity"
        case .ps5: return Self.input("hdmi.HDMIInputService%2FHW3")
        case .tv: return Self.input("tuner.TunerInputService%2FHW0")
        case .wii: return Self.input("composite.CompositeInputService%2FHW1")
        }
    }

    // 0x10008000 = NEW_TASK | CLEAR_TASK: sin empezar de cero, la segunda visita a la PS5 sale en negro.
    private static func input(_ id: String) -> String {
        "am start -f 0x10008000 -a android.intent.action.VIEW -d 'content://android.media.tv/passthrough/com.mediatek.tvinput%2F." + id + "'"
    }
}

// MARK: - Conexión

final class Remote: ObservableObject {
    enum State: Equatable { case connecting, searching, connected, asleep, offline, unauthorized, noAdb }

    @Published private(set) var state: State = .connecting
    @Published private(set) var screen = "Mando"

    private static let model = "MiTV-MSSP3"
    private let link = DispatchQueue(label: "mando.conexion")   // conectar, buscar y preguntar el estado
    private let keys = DispatchQueue(label: "mando.teclas")     // escribir en la sesión abierta
    private var shell: Process?                                 // solo se toca en `keys`
    private var pipe: FileHandle?                               // solo se toca en `keys`
    private var ip: String?                                     // solo se toca en `link`
    private var nextScan = Date.distantPast                     // solo se toca en `link`
    private var front = ""                                      // solo en el hilo principal

    private let adb = ["/opt/homebrew/bin/adb", "/usr/local/bin/adb",
                       NSHomeDirectory() + "/Library/Android/sdk/platform-tools/adb"]
        .first { FileManager.default.isExecutableFile(atPath: $0) }
    private let ipFile = Bundle.main.object(forInfoDictionaryKey: "TVIPFile") as? String

    func start() {
        guard adb != nil else { state = .noAdb; return }
        link.async { self.loop() }
    }

    private func loop() {
        if ip == nil { connect() }
        if ip != nil && !poll() { drop() }
        link.asyncAfter(deadline: .now() + 2.5) { self.loop() }
    }

    private func connect() {
        let saved = savedIP()
        if let saved {
            switch probe(saved) {
            case .tv: attach(saved); return
            case .unauthorized: publish(.unauthorized); return
            case .no: break
            }
        }
        guard Date() >= nextScan else { return }
        publish(.searching)
        for host in LAN.hosts(withOpenPort: 5555) where host != saved {
            switch probe(host) {
            case .tv: save(host); attach(host); return
            case .unauthorized: publish(.unauthorized); nextScan = Date() + 10; return
            case .no: break
            }
        }
        nextScan = Date() + 20
        publish(.offline)
    }

    private enum Probe { case tv, unauthorized, no }

    private func probe(_ host: String) -> Probe {
        let serial = host + ":5555"
        let known = run(["devices"], 5)?.contains(serial + "\t") ?? false
        _ = run(["connect", serial], 5)
        if let model = run(["-s", serial, "shell", "getprop ro.product.model"], 5)?
            .trimmingCharacters(in: .whitespacesAndNewlines), !model.isEmpty {
            if model == Self.model { return .tv }
            if !known { _ = run(["disconnect", serial], 3) } // era otro aparato
            return .no
        }
        let devices = run(["devices"], 5) ?? ""
        if devices.contains(serial + "\tunauthorized") { return .unauthorized }
        _ = run(["disconnect", serial], 3) // una conexión muerta impide volver a conectar
        return .no
    }

    private func attach(_ host: String) {
        ip = host
        let serial = host + ":5555"
        keys.sync {
            closeShell()
            let p = Process(), input = Pipe()
            p.executableURL = URL(fileURLWithPath: adb!)
            p.arguments = ["-s", serial, "shell"]
            p.standardInput = input
            p.standardOutput = FileHandle.nullDevice
            p.standardError = FileHandle.nullDevice
            guard (try? p.run()) != nil else { return }
            shell = p; pipe = input.fileHandleForWriting
            write(Self.keyFunction)
        }
    }

    private func drop() {
        ip = nil
        nextScan = .distantPast
        keys.sync { closeShell() }
        publish(.connecting)
    }

    private func closeShell() {
        try? pipe?.close()
        shell?.terminate()
        shell = nil; pipe = nil
    }

    /// Escribe pulsar, sincronizar, soltar y sincronizar de una vez en el receptor de infrarrojos:
    /// unos 50 ms, contra los 800 de `input keyevent`, que arranca una máquina virtual cada vez.
    private static let keyFunction = #"""
    Z='\x00\x00\x00\x00\x00\x00\x00\x00'; S="$Z$Z"
    k() { printf "$Z\\x01\\x00\\x$1\\x00\\x01\\x00\\x00\\x00$S$Z\\x01\\x00\\x$1\\x00\\x00\\x00\\x00\\x00$S" > /dev/input/event0; }

    """#

    private func write(_ text: String) {
        do { try pipe?.write(contentsOf: Data(text.utf8)) } catch { closeShell() }
    }

    /// Pregunta qué hay en pantalla. Falso si la tele ya no contesta.
    private func poll() -> Bool {
        guard let ip else { return false }
        let alive = keys.sync { shell?.isRunning ?? false }
        guard alive, let out = run(["-s", ip + ":5555", "shell",
            "dumpsys power | grep mWakefulness=; dumpsys activity activities | grep mResumedActivity; "
            + "dumpsys tv_input | grep ' inputId: '; true"], 6), out.contains("mWakefulness=") else { return false }
        let awake = out.contains("mWakefulness=Awake")
        let package = out.components(separatedBy: " u0 ").dropFirst().first?
            .components(separatedBy: "/").first ?? ""
        let name = Self.name(package, inputs: out)
        DispatchQueue.main.async {
            self.front = package
            self.screen = awake ? name : "En reposo"
            self.state = awake ? .connected : .asleep
        }
        return true
    }

    private static func name(_ package: String, inputs: String) -> String {
        if package == "com.mediatek.wwtv.tvcenter" {
            if inputs.contains("inputId: com.mediatek.tvinput/.composite") { return "Wii" }
            if inputs.contains("inputId: com.mediatek.tvinput/.tuner") { return "TV" }
            if inputs.contains("HDMIInputService/HW3") || inputs.contains("HDMIInputService/HDMI2") { return "PS5" }
            if inputs.contains("HDMIInputService/HW4") || inputs.contains("HDMIInputService/HDMI3") { return "USB-C" }
            return "Entrada"
        }
        let known = ["com.google.android.youtube.tv": "YouTube", "dev.mrtin.inicio": "Inicio",
                     "com.netflix.ninja": "Netflix", "com.spotify.tv.android": "Spotify",
                     "com.android.tv.settings": "Ajustes", "tv.twitch.android.app": "Twitch",
                     "com.kick.mobile": "Kick", "tv.accedo.mitele_xdk": "Mitele", "com.rblive.app": "RBTV",
                     "com.stremio.one": "Stremio", "com.android.vending": "Play Store",
                     "com.mitv.tvhome.mitvplus": "Mi TV+", "com.mitv.tvhome.atv": "PatchWall",
                     "com.dailymotion.dailymotion": "Dailymotion", "com.tcl.browser": "Navegador"]
        return known[package] ?? package.components(separatedBy: ".").last?.capitalized ?? "Tele"
    }

    // MARK: Órdenes

    private var ready: Bool { state == .connected || state == .asleep }

    /// Todo va por la misma sesión y en orden. Sin conexión, pita.
    private func send(_ line: String) {
        guard ready else { NSSound.beep(); return }
        keys.async { self.write(line + "\n") }
    }

    func press(_ key: Key) { send("k " + String(format: "%02x", key.rawValue)) }

    func open(_ target: Target) { launch(target.command) }

    // En segundo plano, para que las teclas no esperen a que la app arranque.
    private func launch(_ command: String) { send("(input keyevent WAKEUP; \(command)) >/dev/null 2>&1 &") }

    func type(_ text: String) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !text.isEmpty else { return }
        if front == "com.google.android.youtube.tv" {
            // YouTube no usa el teclado de Android: se le pide la búsqueda directamente.
            var safe = CharacterSet.alphanumerics.intersection(CharacterSet(charactersIn: Unicode.Scalar(0)..."\u{7f}"))
            safe.insert(charactersIn: "-_.")
            let query = text.addingPercentEncoding(withAllowedCharacters: safe) ?? ""
            launch("am start -a android.intent.action.VIEW -d 'https://www.youtube.com/results?search_query=\(query)' com.google.android.youtube.tv")
        } else {
            // `input text` solo admite ASCII: se quitan los acentos. %s es el espacio.
            let plain = text.folding(options: .diacriticInsensitive, locale: nil)
                .filter { $0.isASCII && !$0.isNewline }
                .replacingOccurrences(of: "'", with: "'\\''")
                .replacingOccurrences(of: " ", with: "%s")
            send("input text '\(plain)' </dev/null >/dev/null 2>&1")
        }
    }

    func togglePower() {
        guard ready else { NSSound.beep(); return }
        if state == .asleep { send("input keyevent WAKEUP </dev/null"); return }
        let key = "powerOffWarned"
        if !UserDefaults.standard.bool(forKey: key) {
            let alert = NSAlert()
            alert.messageText = "¿Apagar la tele?"
            alert.informativeText = "Si al apagarse pierde la wifi, este mando no podrá encenderla: tendrás que usar el botón de la propia tele."
            alert.addButton(withTitle: "Apagar")
            alert.addButton(withTitle: "Cancelar")
            alert.showsSuppressionButton = true
            guard alert.runModal() == .alertFirstButtonReturn else { return }
            if alert.suppressionButton?.state == .on { UserDefaults.standard.set(true, forKey: key) }
        }
        send("input keyevent SLEEP </dev/null")
    }

    func close() { keys.sync { closeShell() } }

    // MARK: Utilidades

    private func publish(_ new: State) {
        DispatchQueue.main.async { self.state = new; self.screen = "Mando" }
    }

    private func savedIP() -> String? {
        let file = ipFile.flatMap { try? String(contentsOfFile: $0, encoding: .utf8) }
        let value = (file ?? UserDefaults.standard.string(forKey: "ip"))?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        return value.isEmpty ? nil : value
    }

    private func save(_ host: String) {
        UserDefaults.standard.set(host, forKey: "ip")
        if let ipFile { try? (host + "\n").write(toFile: ipFile, atomically: true, encoding: .utf8) }
    }

    /// Ejecuta adb y devuelve su salida, o nil si falla o tarda demasiado.
    private func run(_ args: [String], _ timeout: TimeInterval) -> String? {
        let p = Process(), out = Pipe()
        p.executableURL = URL(fileURLWithPath: adb!)
        p.arguments = args
        p.standardInput = FileHandle.nullDevice
        p.standardOutput = out
        p.standardError = FileHandle.nullDevice
        guard (try? p.run()) != nil else { return nil }
        let timer = DispatchWorkItem { if p.isRunning { p.terminate() } }
        DispatchQueue.global().asyncAfter(deadline: .now() + timeout, execute: timer)
        // Hasta que adb cierra la salida; `availableData` no espera al servidor de adb, que la hereda.
        var data = Data()
        let done = DispatchSemaphore(value: 0)
        p.terminationHandler = { _ in done.signal() }
        out.fileHandleForReading.readabilityHandler = { h in
            let chunk = h.availableData
            if chunk.isEmpty { h.readabilityHandler = nil } else { self.lock.withLock { data.append(chunk) } }
        }
        if p.isRunning { done.wait() }
        timer.cancel()
        out.fileHandleForReading.readabilityHandler = nil
        // Lo que quedara en la tubería al terminar.
        let fd = out.fileHandleForReading.fileDescriptor
        _ = fcntl(fd, F_SETFL, O_NONBLOCK)
        var buffer = [UInt8](repeating: 0, count: 65536)
        lock.lock(); defer { lock.unlock() }
        while true {
            let n = read(fd, &buffer, buffer.count)
            if n <= 0 { break }
            data.append(contentsOf: buffer[0..<n])
        }
        return p.terminationStatus == 0 ? String(decoding: data, as: UTF8.self) : nil
    }
    private let lock = NSLock()
}

// MARK: - Buscar la tele en la red

enum LAN {
    /// Prueba a la vez las 254 direcciones de la red de casa y devuelve las que tienen el puerto abierto.
    static func hosts(withOpenPort port: UInt16) -> [String] {
        var found: [String] = []
        for prefix in prefixes() {
            var pending: [(fd: Int32, host: String)] = []
            for n in 1...254 {
                let host = "\(prefix).\(n)"
                var addr = sockaddr_in()
                addr.sin_len = UInt8(MemoryLayout<sockaddr_in>.size)
                addr.sin_family = sa_family_t(AF_INET)
                addr.sin_port = port.bigEndian
                inet_pton(AF_INET, host, &addr.sin_addr)
                let fd = socket(AF_INET, SOCK_STREAM, 0)
                guard fd >= 0 else { continue }
                _ = fcntl(fd, F_SETFL, O_NONBLOCK)
                let r = withUnsafePointer(to: &addr) {
                    $0.withMemoryRebound(to: sockaddr.self, capacity: 1) {
                        Darwin.connect(fd, $0, socklen_t(MemoryLayout<sockaddr_in>.size))
                    }
                }
                if r == 0 { found.append(host); close(fd) }
                else if errno == EINPROGRESS { pending.append((fd, host)) }
                else { close(fd) }
            }
            let end = Date() + 1.5
            while !pending.isEmpty, end.timeIntervalSinceNow > 0 {
                var polls = pending.map { pollfd(fd: $0.fd, events: Int16(POLLOUT), revents: 0) }
                guard poll(&polls, nfds_t(polls.count), Int32(end.timeIntervalSinceNow * 1000)) > 0 else { break }
                for (i, p) in polls.enumerated().reversed() where p.revents != 0 {
                    var error: Int32 = 0
                    var size = socklen_t(MemoryLayout<Int32>.size)
                    getsockopt(p.fd, SOL_SOCKET, SO_ERROR, &error, &size)
                    if error == 0 { found.append(pending[i].host) }
                    close(p.fd)
                    pending.remove(at: i)
                }
            }
            pending.forEach { close($0.fd) }
        }
        return found
    }

    /// Las redes privadas a las que está conectado el Mac (wifi o cable), como "a.b.c".
    private static func prefixes() -> [String] {
        var list: UnsafeMutablePointer<ifaddrs>?
        guard getifaddrs(&list) == 0 else { return [] }
        defer { freeifaddrs(list) }
        var out: [String] = []
        for item in sequence(first: list, next: { $0?.pointee.ifa_next }) {
            guard let i = item?.pointee, let sa = i.ifa_addr, sa.pointee.sa_family == UInt8(AF_INET),
                  String(cString: i.ifa_name).hasPrefix("en") else { continue }
            var name = [CChar](repeating: 0, count: Int(NI_MAXHOST))
            getnameinfo(sa, socklen_t(sa.pointee.sa_len), &name, socklen_t(name.count), nil, 0, NI_NUMERICHOST)
            let prefix = String(cString: name).split(separator: ".").prefix(3).joined(separator: ".")
            if !prefix.hasPrefix("169.254"), !out.contains(prefix) { out.append(prefix) }
        }
        return out
    }
}

// MARK: - Aspecto

/// Combinación «Bosque»: verdes y mostaza claro. La misma está en icono.swift.
extension Color {
    static let window = Color(red: 0.078, green: 0.188, blue: 0.165)  // #14302A
    static let dark = Color(red: 0.231, green: 0.373, blue: 0.329)    // #3B5F54
    static let light = Color(red: 0.333, green: 0.478, blue: 0.431)   // #557A6E, la fila de arriba
    static let mustard = Color(red: 0.965, green: 0.769, blue: 0.325)  // #F6C453
}

struct RoundStyle: ButtonStyle {
    let color: Color
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .foregroundStyle(color == .mustard ? Color.window : .white)
            .frame(width: 48, height: 48)
            .background(Circle().fill(color))
            .overlay(Circle().fill(.white.opacity(configuration.isPressed ? 0.28 : 0)))
            .overlay(Circle().strokeBorder(.white.opacity(0.16), lineWidth: 1))
            .contentShape(Circle())
    }
}

struct Pad: View {
    @ObservedObject var remote: Remote
    @Binding var typing: Bool

    var body: some View {
        Grid(horizontalSpacing: 6, verticalSpacing: 6) {
            GridRow {
                key("arrow.uturn.backward", "Atrás (Esc)", .light) { remote.press(.back) }
                key("house", "Inicio (H)", .light) { remote.press(.home) }
                key("line.3.horizontal", "Menú (M)", .light) { remote.press(.menu) }
                key("power", "Encender o apagar", .mustard) { remote.togglePower() }
            }
            GridRow {
                key("play.rectangle.fill", "YouTube (Y)", .dark) { remote.open(.youtube) }
                key("chevron.up", "Arriba", .dark, repeats: true) { remote.press(.up) }
                word("PS5", "PS5 (P)") { remote.open(.ps5) }
                key("speaker.plus", "Subir volumen (+)", .mustard, repeats: true) { remote.press(.volumeUp) }
            }
            GridRow {
                key("chevron.left", "Izquierda", .dark, repeats: true) { remote.press(.left) }
                word("OK", "OK (Intro)") { remote.press(.ok) }
                key("chevron.right", "Derecha", .dark, repeats: true) { remote.press(.right) }
                key("speaker.minus", "Bajar volumen (−)", .mustard, repeats: true) { remote.press(.volumeDown) }
            }
            GridRow {
                word("TV", "Antena (T)") { remote.open(.tv) }
                key("chevron.down", "Abajo", .dark, repeats: true) { remote.press(.down) }
                word("Wii", "Wii (W)") { remote.open(.wii) }
                key("speaker.slash", "Silencio (S)", .mustard) { remote.press(.mute) }
            }
            GridRow {
                key("backward.fill", "Retroceder", .dark) { remote.press(.rewind) }
                key("playpause.fill", "Reproducir o pausar (espacio)", .dark) { remote.press(.playPause) }
                key("forward.fill", "Avanzar", .dark) { remote.press(.forward) }
                key("keyboard", "Escribir en la tele (/)", .mustard) { typing.toggle() }
            }
        }
    }

    private func key(_ symbol: String, _ help: String, _ color: Color, repeats: Bool = false,
                     _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Image(systemName: symbol).font(.system(size: 19, weight: .regular)) }
            .buttonStyle(RoundStyle(color: color))
            .buttonRepeatBehavior(repeats ? .enabled : .disabled)
            .focusable(false)
            .help(help)
            .accessibilityLabel(help)
    }

    private func word(_ text: String, _ help: String, _ action: @escaping () -> Void) -> some View {
        Button(action: action) { Text(text).font(.system(size: 15, weight: .medium)) }
            .buttonStyle(RoundStyle(color: .dark))
            .focusable(false)
            .help(help)
            .accessibilityLabel(help)
    }
}

struct MandoView: View {
    @ObservedObject var remote: Remote
    @State private var typing = false
    @State private var text = ""
    @FocusState private var focused: Bool

    private var status: String {
        switch remote.state {
        case .connecting: return "Conectando…"
        case .searching: return "Buscando la tele…"
        case .connected, .asleep: return "Mi TV"
        case .offline: return "No encuentro la tele"
        case .unauthorized: return "Acepta el permiso en la tele"
        case .noAdb: return "Falta adb"
        }
    }

    var body: some View {
        VStack(spacing: 10) {
            VStack(alignment: .trailing, spacing: 0) {
                Text(status).font(.system(size: 14)).foregroundStyle(.white.opacity(0.55))
                if typing {
                    TextField("Escribir en la tele", text: $text)
                        .textFieldStyle(.plain)
                        .multilineTextAlignment(.trailing)
                        .font(.system(size: 20))
                        .focused($focused)
                        .onSubmit { remote.type(text); text = ""; typing = false }
                        .onExitCommand { typing = false }
                        .frame(height: 38)
                } else {
                    Text(remote.screen).font(.system(size: 30))
                        .foregroundStyle(.white.opacity(0.9))
                        .lineLimit(1).minimumScaleFactor(0.5)
                        .frame(height: 38)
                }
            }
            .frame(maxWidth: .infinity, alignment: .trailing)
            .padding(.horizontal, 6)
            Pad(remote: remote, typing: $typing)
        }
        .padding(.horizontal, 10)
        .padding(.top, 44)
        .padding(.bottom, 12)
        .frame(width: 230, height: 388, alignment: .top)
        .background(Color.window)
        .ignoresSafeArea()
        .preferredColorScheme(.dark)
        .onChange(of: typing) { _, on in focused = on }
        .onReceive(NotificationCenter.default.publisher(for: .startTyping)) { _ in typing = true }
    }
}

extension Notification.Name { static let startTyping = Notification.Name("mando.escribir") }

// MARK: - App

final class AppDelegate: NSObject, NSApplicationDelegate {
    private static let size = NSSize(width: 230, height: 388)
    private let remote = Remote()
    private var window: NSWindow!
    private var lastRepeat = Date.distantPast

    func applicationDidFinishLaunching(_: Notification) {
        signal(SIGPIPE, SIG_IGN) // si la sesión de adb se cae, escribir en ella no debe cerrar la app
        menu()
        let host = NSHostingView(rootView: MandoView(remote: remote))
        host.sizingOptions = [] // el tamaño lo fija la ventana
        window = NSWindow(contentRect: NSRect(origin: .zero, size: Self.size),
                          styleMask: [.titled, .closable, .miniaturizable, .fullSizeContentView],
                          backing: .buffered, defer: false)
        window.title = "Mando"
        window.titleVisibility = .hidden
        window.titlebarAppearsTransparent = true
        window.isMovableByWindowBackground = true
        window.isReleasedWhenClosed = false
        window.backgroundColor = NSColor(Color.window)
        window.contentView = host
        window.center()
        window.setFrameAutosaveName("Mando")
        window.setContentSize(Self.size)
        window.makeKeyAndOrderFront(nil)
        NSApp.activate()
        NSEvent.addLocalMonitorForEvents(matching: .keyDown) { [weak self] in self?.key($0) ?? $0 }
        remote.start()
    }

    func applicationShouldTerminateAfterLastWindowClosed(_: NSApplication) -> Bool { true }
    func applicationWillTerminate(_: Notification) { remote.close() }

    /// El teclado del Mac hace de mando, salvo mientras se escribe texto.
    private func key(_ event: NSEvent) -> NSEvent? {
        if window.firstResponder is NSText || !window.isKeyWindow { return event }
        if !event.modifierFlags.isDisjoint(with: [.command, .control, .option]) { return event }
        let key: Key? = switch event.keyCode {
        case 123: .left
        case 124: .right
        case 125: .down
        case 126: .up
        case 36, 76: .ok
        case 53, 51: .back
        case 49: .playPause
        default: nil
        }
        if let key { return tap(event, repeats: [.left, .right, .up, .down].contains(key)) { remote.press(key) } }
        switch event.charactersIgnoringModifiers?.lowercased() {
        case "+", "=": return tap(event, repeats: true) { remote.press(.volumeUp) }
        case "-": return tap(event, repeats: true) { remote.press(.volumeDown) }
        case "s": return tap(event) { remote.press(.mute) }
        case "h": return tap(event) { remote.press(.home) }
        case "m": return tap(event) { remote.press(.menu) }
        case "y": return tap(event) { remote.open(.youtube) }
        case "p": return tap(event) { remote.open(.ps5) }
        case "t": return tap(event) { remote.open(.tv) }
        case "w": return tap(event) { remote.open(.wii) }
        case "/": return tap(event) { NotificationCenter.default.post(name: .startTyping, object: nil) }
        default: return event
        }
    }

    /// Con la tecla mantenida, como mucho una pulsación cada 110 ms, para no acumular cola.
    private func tap(_ event: NSEvent, repeats: Bool = false, _ action: () -> Void) -> NSEvent? {
        if event.isARepeat && (!repeats || Date().timeIntervalSince(lastRepeat) < 0.11) { return nil }
        lastRepeat = Date()
        action()
        return nil
    }

    private func menu() {
        let main = NSMenu()
        func add(_ title: String, _ items: [NSMenuItem]) {
            let item = NSMenuItem(), sub = NSMenu(title: title)
            items.forEach(sub.addItem)
            item.submenu = sub
            main.addItem(item)
        }
        add("Mando", [NSMenuItem(title: "Ocultar Mando", action: #selector(NSApplication.hide(_:)), keyEquivalent: "h"),
                      NSMenuItem(title: "Salir de Mando", action: #selector(NSApplication.terminate(_:)), keyEquivalent: "q")])
        add("Edición", [NSMenuItem(title: "Cortar", action: #selector(NSText.cut(_:)), keyEquivalent: "x"),
                        NSMenuItem(title: "Copiar", action: #selector(NSText.copy(_:)), keyEquivalent: "c"),
                        NSMenuItem(title: "Pegar", action: #selector(NSText.paste(_:)), keyEquivalent: "v"),
                        NSMenuItem(title: "Seleccionar todo", action: #selector(NSText.selectAll(_:)), keyEquivalent: "a")])
        add("Ventana", [NSMenuItem(title: "Cerrar", action: #selector(NSWindow.performClose(_:)), keyEquivalent: "w"),
                        NSMenuItem(title: "Minimizar", action: #selector(NSWindow.performMiniaturize(_:)), keyEquivalent: "m")])
        NSApp.mainMenu = main
    }
}

@main
enum Main {
    static func main() {
        let app = NSApplication.shared
        let delegate = AppDelegate()
        app.delegate = delegate
        app.setActivationPolicy(.regular)
        withExtendedLifetime(delegate) { app.run() }
    }
}
