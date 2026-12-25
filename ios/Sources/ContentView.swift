import SwiftUI
import UIKit

struct DiscoveredDevice: Identifiable, Hashable {
    let id = UUID()
    let name: String
    let host: String
}

final class DiscoveryModel: NSObject, ObservableObject, NetServiceBrowserDelegate, NetServiceDelegate {
    @Published var devices: [DiscoveredDevice] = []
    @Published var scanning = false
    private let browser = NetServiceBrowser()
    private var services: [NetService] = []
    override init() { super.init(); browser.delegate = self }
    func scan() {
        devices.removeAll(); services.removeAll(); scanning = true
        browser.stop()
        browser.searchForServices(ofType: "_zankkb._tcp.", inDomain: "local.")
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { [weak self] in self?.browser.stop(); self?.scanning = false }
    }
    func netServiceBrowser(_ browser: NetServiceBrowser, didFind service: NetService, moreComing: Bool) {
        services.append(service); service.delegate = self; service.resolve(withTimeout: 5)
    }
    func netServiceDidResolveAddress(_ sender: NetService) {
        guard let host = sender.hostName else { return }
        let clean = host.hasSuffix(".") ? String(host.dropLast()) : host
        let name = sender.name
        DispatchQueue.main.async { if !self.devices.contains(where: { $0.host == clean }) { self.devices.append(DiscoveredDevice(name: name, host: clean)) } }
    }
    func netService(_ sender: NetService, didNotResolve errorDict: [String : NSNumber]) {}
}

struct ContentView: View {
    @AppStorage("boxHost") private var host: String = "192.168.1.7"
    @StateObject private var discovery = DiscoveryModel()
    @State private var text: String = ""
    @State private var status: String = "HazÃ„Â±r"
    @State private var connected = false
    @State private var showSettings = false
    @State private var showText = false
    @State private var showPad = false
    @State private var lastPoint: CGPoint? = nil
    @State private var dragMoved = false

    private var baseURL: URL? {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !h.isEmpty else { return nil }
        if h.hasPrefix("http://") || h.hasPrefix("https://") { return URL(string: h) }
        return URL(string: "http://\(h):8765")
    }

    var body: some View {
        ZStack {
            LinearGradient(colors: [Color(red:0.08,green:0.09,blue:0.13), Color(red:0.14,green:0.15,blue:0.20)], startPoint: .top, endPoint: .bottom).ignoresSafeArea()
            VStack(spacing: 14) {
                header
                Spacer(minLength: 0)
                dpad
                Spacer(minLength: 0)
                controlsRow
                Spacer(minLength: 0)
                bottomRow
                statusBar
            }
            .padding(.horizontal, 18)
            .padding(.vertical, 10)
        }
        .sheet(isPresented: $showSettings) { settingsSheet }
        .sheet(isPresented: $showText) { textSheet }
        .sheet(isPresented: $showPad) { padSheet }
        .onAppear { connect() }
    }

    var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("Zank KB").font(.system(size: 28, weight: .bold)).foregroundColor(.white)
                HStack(spacing: 6) {
                    Circle().fill(connected ? Color.green : Color.orange).frame(width: 8, height: 8)
                    Text(connected ? host : "BaÃ„Å¸lÃ„Â± deÃ„Å¸il").font(.caption).foregroundColor(.gray)
                }
            }
            Spacer()
            Button(action: { hideKeyboard(); showSettings = true }) {
                Image(systemName: "gearshape.fill").font(.system(size: 20)).foregroundColor(.white)
                    .frame(width: 42, height: 42).background(Color.white.opacity(0.12)).clipShape(Circle())
            }
        }
    }

    var dpad: some View {
        VStack(spacing: 10) {
            dpadArrow("chevron.up", "up")
            HStack(spacing: 18) {
                dpadArrow("chevron.left", "left")
                Button(action: { sendKey("ok") }) {
                    ZStack {
                        Circle().fill(LinearGradient(colors: [Color(red:0.25,green:0.56,blue:1.0), Color(red:0.10,green:0.28,blue:0.78)], startPoint: .top, endPoint: .bottom))
                        Circle().stroke(Color.white.opacity(0.25), lineWidth: 1)
                        Text("OK").font(.system(size: 22, weight: .heavy)).foregroundColor(.white)
                    }
                    .frame(width: 92, height: 92)
                    .shadow(color: Color.blue.opacity(0.45), radius: 10, y: 4)
                }
                dpadArrow("chevron.right", "right")
            }
            dpadArrow("chevron.down", "down")
        }
    }

    func dpadArrow(_ icon: String, _ key: String) -> some View {
        Button(action: { sendKey(key) }) {
            Image(systemName: icon)
                .font(.system(size: 28, weight: .bold))
                .foregroundColor(.white)
                .frame(width: 78, height: 78)
                .background(Color.white.opacity(0.10))
                .clipShape(RoundedRectangle(cornerRadius: 20))
                .overlay(RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.14), lineWidth: 1))
        }
    }

    var controlsRow: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                actionBtn("arrow.uturn.backward", "Geri") { sendKey("back") }
                actionBtn("gearshape", "Ayarlar") { hideKeyboard(); showSettings = true }
                actionBtn("line.3.horizontal", "MenÃƒÂ¼") { hideKeyboard(); showSettings = true }
            }
            HStack(spacing: 12) {
                actionBtn("speaker.minus.fill", "Ses -") { sendKey("volume_down") }
                actionBtn("speaker.slash.fill", "Sessiz") { sendKey("mute") }
                actionBtn("speaker.plus.fill", "Ses +") { sendKey("volume_up") }
            }
        }
    }

    func actionBtn(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 6) {
                Image(systemName: icon).font(.system(size: 20, weight: .semibold))
                Text(label).font(.system(size: 12, weight: .medium))
            }
            .foregroundColor(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background(Color.white.opacity(0.09))
            .clipShape(RoundedRectangle(cornerRadius: 16))
            .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.10), lineWidth: 1))
        }
    }

    var bottomRow: some View {
        HStack(spacing: 12) {
            Button(action: { hideKeyboard(); showText = true }) {
                HStack { Image(systemName: "keyboard"); Text("Metin").bold() }
                    .foregroundColor(.white).frame(maxWidth: .infinity).padding(.vertical, 16)
                    .background(Color.white.opacity(0.10)).clipShape(RoundedRectangle(cornerRadius: 16))
            }
            Button(action: { hideKeyboard(); showPad = true }) {
                HStack { Image(systemName: "hand.draw"); Text("Touchpad").bold() }
                    .foregroundColor(.white).frame(maxWidth: .infinity).padding(.vertical, 16)
                    .background(Color.white.opacity(0.10)).clipShape(RoundedRectangle(cornerRadius: 16))
            }
        }
    }

    var statusBar: some View {
        Text(status).font(.footnote).foregroundColor(connected ? .green : .orange)
            .frame(maxWidth: .infinity, alignment: .leading).padding(.horizontal, 4)
    }

    var settingsSheet: some View {
        NavigationView {
            Form {
                Section(header: Text("Box baÃ„Å¸lantÃ„Â±sÃ„Â±")) {
                    TextField("IP (ÃƒÂ¶rn. 192.168.1.7)", text: $host)
                        .keyboardType(.numbersAndPunctuation).autocapitalization(.none).disableAutocorrection(true)
                    HStack {
                        Button("BaÃ„Å¸lan") { connect() }
                        Spacer()
                        Text(connected ? "BaÃ„Å¸lÃ„Â±" : "BaÃ„Å¸lÃ„Â± deÃ„Å¸il").foregroundColor(connected ? .green : .secondary)
                    }
                    Button(discovery.scanning ? "TaranÃ„Â±yor..." : "CihazlarÃ„Â± Tara") { discovery.scan() }.disabled(discovery.scanning)
                }
                if !discovery.devices.isEmpty {
                    Section(header: Text("Bulunan cihazlar")) {
                        ForEach(discovery.devices) { d in
                            Button(action: { host = d.host; connect() }) {
                                HStack { VStack(alignment: .leading) { Text(d.name); Text(d.host).font(.caption).foregroundColor(.secondary) }; Spacer(); Image(systemName: "chevron.right") }
                            }
                        }
                    }
                }
                Section(header: Text("Bilgi")) {
                    Text("Aynı Wi-Fi ağında olun. Box'ta Zank KB erişilebilirlik servisi açık olmalı.").font(.footnote)
                    Text(appVersionText).font(.footnote).foregroundColor(.secondary)
                }
            }
            .navigationTitle("Ayarlar")
            .navigationBarItems(trailing: Button("Kapat") { showSettings = false })
        }
    }

    var textSheet: some View {
        ZStack {
            Color(red: 0.10, green: 0.11, blue: 0.14).ignoresSafeArea()
            VStack(spacing: 18) {
                HStack {
                    Text("Metin").font(.system(size: 28, weight: .bold)).foregroundColor(.white)
                    Spacer()
                    Button(action: { hideKeyboard(); showText = false }) {
                        Image(systemName: "xmark.circle.fill").font(.system(size: 28)).foregroundColor(.gray)
                    }
                }
                .padding(.horizontal)

                TextEditor(text: $text)
                    .frame(minHeight: 140)
                    .padding(12)
                    .background(Color.white.opacity(0.10))
                    .foregroundColor(.white)
                    .font(.system(size: 18))
                    .cornerRadius(16)
                    .overlay(RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.15), lineWidth: 1))
                    .padding(.horizontal)

                VStack(spacing: 12) {
                    HStack(spacing: 12) {
                        bigActionBtn("paperplane.fill", "GÃƒÂ¶nder", color: Color(red:0.22, green:0.52, blue:1.0)) { sendText() }
                        bigActionBtn("doc.on.clipboard", "YapÃ„Â±Ã…Å¸tÃ„Â±r+GÃƒÂ¶nder", color: Color.white.opacity(0.14)) { pasteAndSend() }
                    }
                    HStack(spacing: 12) {
                        bigActionBtn("delete.left.fill", "Sil", color: Color.white.opacity(0.14)) { sendKey("backspace") }
                        bigActionBtn("return", "Enter", color: Color.white.opacity(0.14)) { sendKey("enter") }
                    }
                }
                .padding(.horizontal)

                Text(status).font(.footnote).foregroundColor(.gray).padding(.horizontal)
                Spacer()
            }
            .padding(.top, 20)
        }
    }

    func bigActionBtn(_ icon: String, _ label: String, color: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 10) {
                Image(systemName: icon).font(.system(size: 20, weight: .semibold))
                Text(label).font(.system(size: 17, weight: .semibold))
            }
            .foregroundColor(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 18)
            .background(color)
            .clipShape(RoundedRectangle(cornerRadius: 16))
        }
    }

    var padSheet: some View {
        ZStack {
            Color(red: 0.10, green: 0.11, blue: 0.14).ignoresSafeArea()
            VStack(spacing: 16) {
                HStack {
                    Text("Touchpad").font(.system(size: 28, weight: .bold)).foregroundColor(.white)
                    Spacer()
                    Button(action: { showPad = false }) {
                        Image(systemName: "xmark.circle.fill").font(.system(size: 28)).foregroundColor(.gray)
                    }
                }
                .padding(.horizontal)
                Text("SÃƒÂ¼rÃƒÂ¼kle = imleÃƒÂ§ hareketi, tek tÃ„Â±k = tÃ„Â±klama").font(.footnote).foregroundColor(.gray)
                ZStack {
                    RoundedRectangle(cornerRadius: 20).fill(Color.white.opacity(0.07))
                    RoundedRectangle(cornerRadius: 20).stroke(Color.white.opacity(0.14), lineWidth: 1)
                    Image(systemName: "hand.draw").font(.system(size: 52)).foregroundColor(.white.opacity(0.15))
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .gesture(DragGesture(minimumDistance: 0)
                    .onChanged { value in
                        if let last = lastPoint {
                            let dx = Int((value.location.x - last.x) * 2)
                            let dy = Int((value.location.y - last.y) * 2)
                            if abs(dx) > 1 || abs(dy) > 1 { dragMoved = true; sendMouse(dx: dx, dy: dy, click: false) }
                        } else { dragMoved = false }
                        lastPoint = value.location
                    }
                    .onEnded { _ in
                        if !dragMoved { sendMouse(dx: 0, dy: 0, click: true) }
                        lastPoint = nil; dragMoved = false
                    }
                )
                .padding(.horizontal)
                .padding(.bottom, 16)
            }
            .padding(.top, 20)
        }
    }

    var appVersionText: String {
        let v = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "?"
        let b = Bundle.main.infoDictionary?["CFBundleVersion"] as? String ?? "?"
        return "Sürüm: \(v) (\(b))"
    }

    func hideKeyboard() { UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil) }

    func connect() {
        guard let url = baseURL?.appendingPathComponent("health") else { status = "GeÃƒÂ§ersiz IP"; connected = false; return }
        status = "BaÃ„Å¸lanÃ„Â±yor..."
        var req = URLRequest(url: url); req.timeoutInterval = 3
        URLSession.shared.dataTask(with: req) { _, resp, err in
            DispatchQueue.main.async {
                if let err = err { status = "BaÃ„Å¸lanamadÃ„Â±: \(err.localizedDescription)"; connected = false; return }
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if code == 200 { status = "BaÃ„Å¸landÃ„Â±"; connected = true; showSettings = false }
                else { status = "YanÃ„Â±t: \(code)"; connected = false }
            }
        }.resume()
    }

    func sendText() { hideKeyboard(); guard let url = baseURL?.appendingPathComponent("send") else { status = "Ãƒâ€“nce baÃ„Å¸lan"; return }; var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = text.data(using: .utf8); URLSession.shared.dataTask(with: req) { _,_,err in DispatchQueue.main.async { status = err == nil ? "GÃƒÂ¶nderildi" : "Hata: \(err!.localizedDescription)" } }.resume() }
    func pasteAndSend() { let v = UIPasteboard.general.string ?? ""; if v.isEmpty { status = "Pano boÃ…Å¸"; return }; text = v; sendText() }
    func sendKey(_ key: String) { hideKeyboard(); guard let url = baseURL?.appendingPathComponent("key") else { status = "Ãƒâ€“nce baÃ„Å¸lan"; return }; var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = key.data(using: .utf8); URLSession.shared.dataTask(with: req) { _,_,_ in DispatchQueue.main.async { status = "TuÃ…Å¸: \(key)" } }.resume() }
    func sendMouse(dx: Int, dy: Int, click: Bool) {
        if click { hideKeyboard() }
        guard let base = baseURL else { return }
        var comps = URLComponents(url: base.appendingPathComponent("mouse"), resolvingAgainstBaseURL: false)
        comps?.queryItems = [
            URLQueryItem(name: "dx", value: String(dx)),
            URLQueryItem(name: "dy", value: String(dy)),
            URLQueryItem(name: "click", value: click ? "1" : "0")
        ]
        guard let url = comps?.url else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        URLSession.shared.dataTask(with: req) { _, _, _ in }.resume()
        if click { DispatchQueue.main.async { self.status = "TÃ„Â±k" } }
    }
}
