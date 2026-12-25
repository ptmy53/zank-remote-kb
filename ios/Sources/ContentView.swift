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
        DispatchQueue.main.async {
            if !self.devices.contains(where: { $0.host == clean }) {
                self.devices.append(DiscoveredDevice(name: name, host: clean))
            }
        }
    }
    func netService(_ sender: NetService, didNotResolve errorDict: [String : NSNumber]) {}
}

struct ContentView: View {
    @AppStorage("boxHost") private var host: String = "192.168.1.7"
    @StateObject private var discovery = DiscoveryModel()
    @State private var text: String = ""
    @State private var status: String = "Hazır"
    @State private var connected = false
    @State private var showSettings = false
    @State private var lastPoint: CGPoint? = nil
    @State private var dragMoved = false

    func hideKeyboard() {
        UIApplication.shared.sendAction(#selector(UIResponder.resignFirstResponder), to: nil, from: nil, for: nil)
    }

    private var baseURL: URL? {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !h.isEmpty else { return nil }
        if h.hasPrefix("http://") || h.hasPrefix("https://") { return URL(string: h) }
        return URL(string: "http://\(h):8765")
    }

    var body: some View {
        ZStack {
            Color(red: 0.10, green: 0.11, blue: 0.14).ignoresSafeArea()
            ScrollView {
                VStack(spacing: 18) {
                    header
                    dpad
                    controlsRow
                    textCard
                    touchpadCard
                    Text(status)
                        .font(.footnote)
                        .foregroundColor(connected ? .green : .orange)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .padding(.horizontal, 4)
                }
                .padding(16)
            }
            .simultaneousGesture(TapGesture().onEnded { hideKeyboard() })
        }
        .sheet(isPresented: $showSettings) { settingsSheet }
        .onAppear { connect() }
    }

    var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("Zank KB").font(.title2).bold().foregroundColor(.white)
                Text(connected ? "Bağlı: \(host)" : "Bağlı değil").font(.caption).foregroundColor(connected ? .green : .gray)
            }
            Spacer()
            Button(action: { hideKeyboard(); showSettings = true }) {
                Image(systemName: "gearshape.fill")
                    .font(.system(size: 20))
                    .foregroundColor(.white)
                    .padding(10)
                    .background(Color.white.opacity(0.12))
                    .clipShape(Circle())
            }
        }
    }

    var dpad: some View {
        VStack(spacing: 14) {
            HStack { Spacer(); padBtn("chevron.up", key: "up") ; Spacer() }
            HStack(spacing: 22) {
                padBtn("chevron.left", key: "left")
                Button(action: { sendKey("ok") }) {
                    Text("OK")
                        .font(.title3).bold()
                        .foregroundColor(.white)
                        .frame(width: 84, height: 84)
                        .background(
                            LinearGradient(colors: [Color(red:0.22, green:0.52, blue:1.0), Color(red:0.12, green:0.32, blue:0.85)], startPoint: .top, endPoint: .bottom)
                        )
                        .clipShape(Circle())
                        .shadow(color: Color.blue.opacity(0.5), radius: 8, x: 0, y: 4)
                }
                padBtn("chevron.right", key: "right")
            }
            HStack { Spacer(); padBtn("chevron.down", key: "down"); Spacer() }
        }
        .padding(.vertical, 10)
    }

    func padBtn(_ system: String, key: String) -> some View {
        Button(action: { sendKey(key) }) {
            Image(systemName: system)
                .font(.system(size: 26, weight: .bold))
                .foregroundColor(.white)
                .frame(width: 72, height: 72)
                .background(Color.white.opacity(0.10))
                .clipShape(Circle())
                .overlay(Circle().stroke(Color.white.opacity(0.18), lineWidth: 1))
        }
    }

    var controlsRow: some View {
        VStack(spacing: 12) {
            HStack(spacing: 12) {
                actionBtn("arrow.uturn.backward", label: "Geri", key: "back")
                actionBtn("house.fill", label: "Home", key: "home")
                actionBtn("line.3.horizontal", label: "Menü", key: "menu")
            }
            HStack(spacing: 12) {
                actionBtn("speaker.minus.fill", label: "Ses -", key: "volume_down")
                actionBtn("speaker.slash.fill", label: "Sessiz", key: "mute")
                actionBtn("speaker.plus.fill", label: "Ses +", key: "volume_up")
            }
        }
    }

    func actionBtn(_ system: String, label: String, key: String) -> some View {
        Button(action: { sendKey(key) }) {
            VStack(spacing: 6) {
                Image(systemName: system).font(.system(size: 20, weight: .semibold))
                Text(label).font(.caption2)
            }
            .foregroundColor(.white)
            .frame(maxWidth: .infinity)
            .padding(.vertical, 14)
            .background(Color.white.opacity(0.10))
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .overlay(RoundedRectangle(cornerRadius: 14).stroke(Color.white.opacity(0.12), lineWidth: 1))
        }
    }

    var textCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Metin").font(.headline).foregroundColor(.white)
            HStack {
                TextField("Yaz...", text: $text)
                    .padding(12)
                    .background(Color.white.opacity(0.10))
                    .foregroundColor(.white)
                    .cornerRadius(10)
                Button(action: sendText) {
                    Image(systemName: "paperplane.fill").foregroundColor(.white).padding(12).background(Color.blue).clipShape(Circle())
                }
            }
            HStack(spacing: 10) {
                smallBtn("doc.on.doc", "Kopyala") { UIPasteboard.general.string = text; status = "Kopyalandı" }
                smallBtn("doc.on.clipboard", "Yapıştır") { pasteAndSend() }
                smallBtn("delete.left", "Sil") { sendKey("backspace") }
                smallBtn("return", "Enter") { sendKey("enter") }
            }
        }
        .padding()
        .background(Color.white.opacity(0.06))
        .clipShape(RoundedRectangle(cornerRadius: 18))
    }

    func smallBtn(_ icon: String, _ label: String, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            VStack(spacing: 4) { Image(systemName: icon); Text(label).font(.caption2) }
                .foregroundColor(.white)
                .frame(maxWidth: .infinity)
                .padding(.vertical, 10)
                .background(Color.white.opacity(0.10))
                .clipShape(RoundedRectangle(cornerRadius: 10))
        }
    }

    var touchpadCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack { Text("Touchpad").font(.headline).foregroundColor(.white); Spacer(); Text("Sürükle: hareket • Tek tık: tıkla").font(.caption).foregroundColor(.gray) }
            ZStack {
                RoundedRectangle(cornerRadius: 16).fill(Color.white.opacity(0.07))
                RoundedRectangle(cornerRadius: 16).stroke(Color.white.opacity(0.10), lineWidth: 1)
                Image(systemName: "hand.draw").font(.system(size: 34)).foregroundColor(.white.opacity(0.15))
            }
            .frame(height: 180)
            .contentShape(Rectangle())
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { value in
                    if let last = lastPoint {
                        let dx = Int((value.location.x - last.x) * 2)
                        let dy = Int((value.location.y - last.y) * 2)
                        if abs(dx) > 1 || abs(dy) > 1 {
                            dragMoved = true
                            sendMouse(dx: dx, dy: dy, click: false)
                        }
                    } else {
                        dragMoved = false
                    }
                    lastPoint = value.location
                }
                .onEnded { _ in
                    if !dragMoved { sendMouse(dx: 0, dy: 0, click: true) }
                    lastPoint = nil
                    dragMoved = false
                }
            )
        }
        .padding()
        .background(Color.white.opacity(0.06))
        .clipShape(RoundedRectangle(cornerRadius: 18))
    }

    var settingsSheet: some View {
        NavigationView {
            Form {
                Section(header: Text("Box bağlantısı")) {
                    TextField("IP (örn. 192.168.1.7)", text: $host)
                        .keyboardType(.numbersAndPunctuation)
                        .autocapitalization(.none)
                        .disableAutocorrection(true)
                    HStack {
                        Button("Bağlan") { connect() }
                        Spacer()
                        Text(connected ? "Bağlı" : "Bağlı değil").foregroundColor(connected ? .green : .secondary)
                    }
                    Button(discovery.scanning ? "Taranıyor..." : "Cihazları Tara") { discovery.scan() }
                        .disabled(discovery.scanning)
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
                }
            }
            .navigationTitle("Ayarlar")
            .navigationBarItems(trailing: Button("Kapat") { showSettings = false })
        }
    }

    func connect() {
        guard let url = baseURL?.appendingPathComponent("health") else { status = "Geçersiz IP"; connected = false; return }
        status = "Bağlanıyor..."
        var req = URLRequest(url: url); req.timeoutInterval = 3
        URLSession.shared.dataTask(with: req) { _, resp, err in
            DispatchQueue.main.async {
                if let err = err { status = "Bağlanamadı: \(err.localizedDescription)"; connected = false; return }
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if code == 200 { status = "Bağlandı"; connected = true; showSettings = false }
                else { status = "Yanıt: \(code)"; connected = false }
            }
        }.resume()
    }

    func sendText() { hideKeyboard()
        guard let url = baseURL?.appendingPathComponent("send") else { status = "Önce bağlan"; return }
        var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = text.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, err in
            DispatchQueue.main.async { status = err == nil ? "Gönderildi" : "Hata: \(err!.localizedDescription)" }
        }.resume()
    }

    func pasteAndSend() {
        let v = UIPasteboard.general.string ?? ""
        if v.isEmpty { status = "Pano boş"; return }
        text = v; sendText()
    }

    func sendKey(_ key: String) { hideKeyboard()
        guard let url = baseURL?.appendingPathComponent("key") else { status = "Önce bağlan"; return }
        var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = key.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, _ in DispatchQueue.main.async { status = "Tuş: \(key)" } }.resume()
    }

    func sendMouse(dx: Int, dy: Int, click: Bool) { if click { hideKeyboard() }
        guard let base = baseURL else { return }
        var comps = URLComponents(url: base.appendingPathComponent("mouse"), resolvingAgainstBaseURL: false)
        comps?.queryItems = [URLQueryItem(name: "dx", value: String(dx)), URLQueryItem(name: "dy", value: String(dy)), URLQueryItem(name: "click", value: click ? "1" : "0")]
        guard let url = comps?.url else { return }
        var req = URLRequest(url: url); req.httpMethod = "GET"
        URLSession.shared.dataTask(with: req) { _, _, _ in }.resume()
        if click { DispatchQueue.main.async { status = "Tık" } }
    }
}
