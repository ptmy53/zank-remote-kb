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

    override init() {
        super.init()
        browser.delegate = self
    }

    func scan() {
        devices.removeAll()
        services.removeAll()
        scanning = true
        browser.stop()
        browser.searchForServices(ofType: "_zankkb._tcp.", inDomain: "local.")
        DispatchQueue.main.asyncAfter(deadline: .now() + 5) { [weak self] in
            self?.browser.stop()
            self?.scanning = false
        }
    }

    func netServiceBrowser(_ browser: NetServiceBrowser, didFind service: NetService, moreComing: Bool) {
        services.append(service)
        service.delegate = self
        service.resolve(withTimeout: 5)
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
    @AppStorage("boxHost") private var host: String = ""
    @StateObject private var discovery = DiscoveryModel()
    @State private var text: String = ""
    @State private var status: String = "Bağlı değil"
    @State private var connected = false
    @State private var lastPoint: CGPoint? = nil

    private var baseURL: URL? {
        let h = host.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !h.isEmpty else { return nil }
        if h.hasPrefix("http://") || h.hasPrefix("https://") { return URL(string: h) }
        return URL(string: "http://\(h):8765")
    }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(spacing: 16) {
                    connectCard
                    if connected { remoteCard; textCard; mouseCard }
                    Text(status).font(.footnote).foregroundColor(.secondary).frame(maxWidth: .infinity, alignment: .leading)
                }
                .padding()
            }
            .background(Color(UIColor.systemGroupedBackground))
            .navigationTitle("Zank KB")
        }
        .navigationViewStyle(StackNavigationViewStyle())
    }

    var connectCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Cihaz Bağlantısı").font(.headline)
            HStack {
                TextField("Box IP (örn. 192.168.1.7)", text: $host)
                    .textFieldStyle(RoundedBorderTextFieldStyle())
                    .keyboardType(.numbersAndPunctuation)
                    .autocapitalization(.none)
                    .disableAutocorrection(true)
                Button(action: connect) {
                    Text(connected ? "Yeniden Bağlan" : "Bağlan")
                        .bold()
                }
                .buttonStyle(.borderedProminent)
            }
            HStack {
                Button(discovery.scanning ? "Taranıyor..." : "Cihazları Tara") { discovery.scan() }
                    .buttonStyle(.bordered)
                    .disabled(discovery.scanning)
                if connected {
                    Label("Bağlandı", systemImage: "checkmark.circle.fill").foregroundColor(.green)
                }
            }
            if !discovery.devices.isEmpty {
                Text("Bulunan cihazlar:").font(.caption).foregroundColor(.secondary)
                ForEach(discovery.devices) { d in
                    Button(action: { host = d.host; connect() }) {
                        HStack {
                            Image(systemName: "tv")
                            VStack(alignment: .leading) {
                                Text(d.name).font(.subheadline)
                                Text(d.host).font(.caption).foregroundColor(.secondary)
                            }
                            Spacer()
                            Text("Bağlan").font(.caption)
                        }
                    }
                    .buttonStyle(.bordered)
                }
            }
        }
        .padding()
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(UIColor.secondarySystemGroupedBackground)))
    }

    var remoteCard: some View {
        VStack(spacing: 12) {
            Text("Kumanda").font(.headline).frame(maxWidth: .infinity, alignment: .leading)
            HStack(spacing: 12) {
                remoteButton("Geri", icon: "arrow.backward") { sendKey("back") }
                remoteButton("Home", icon: "house") { sendKey("home") }
                remoteButton("Menü", icon: "line.3.horizontal") { sendKey("menu") }
            }
            VStack(spacing: 8) {
                remoteButton("▲", icon: nil, big: true) { sendKey("up") }
                HStack(spacing: 16) {
                    remoteButton("◀", icon: nil, big: true) { sendKey("left") }
                    remoteButton("OK", icon: nil, big: true, prominent: true) { sendKey("ok") }
                    remoteButton("▶", icon: nil, big: true) { sendKey("right") }
                }
                remoteButton("▼", icon: nil, big: true) { sendKey("down") }
            }
            HStack(spacing: 12) {
                remoteButton("Ses -", icon: "speaker.minus") { sendKey("volume_down") }
                remoteButton("Sessiz", icon: "speaker.slash") { sendKey("mute") }
                remoteButton("Ses +", icon: "speaker.plus") { sendKey("volume_up") }
            }
        }
        .padding()
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(UIColor.secondarySystemGroupedBackground)))
    }

    var textCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Metin Gönder").font(.headline)
            TextField("Yaz...", text: $text).textFieldStyle(RoundedBorderTextFieldStyle())
            HStack {
                Button("Gönder") { sendText() }.buttonStyle(.borderedProminent)
                Button("Kopyala") { UIPasteboard.general.string = text; status = "Kopyalandı" }.buttonStyle(.bordered)
                Button("Yapıştır+Gönder") { pasteAndSend() }.buttonStyle(.bordered)
            }
            HStack {
                Button("Sil") { sendKey("backspace") }.buttonStyle(.bordered)
                Button("Enter") { sendKey("enter") }.buttonStyle(.bordered)
            }
        }
        .padding()
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(UIColor.secondarySystemGroupedBackground)))
    }

    var mouseCard: some View {
        VStack(alignment: .leading, spacing: 10) {
            Text("Fare / Touchpad").font(.headline)
            ZStack {
                RoundedRectangle(cornerRadius: 10).fill(Color.black.opacity(0.15))
                Text("Sürükle = imleç hareketi").foregroundColor(.secondary)
            }
            .frame(height: 180)
            .gesture(DragGesture(minimumDistance: 0)
                .onChanged { value in
                    if let last = lastPoint {
                        let dx = Int((value.location.x - last.x) * 2)
                        let dy = Int((value.location.y - last.y) * 2)
                        if dx != 0 || dy != 0 { sendMouse(dx: dx, dy: dy, click: false) }
                    }
                    lastPoint = value.location
                }
                .onEnded { _ in lastPoint = nil }
            )
            Button("Tıkla") { sendMouse(dx: 0, dy: 0, click: true) }.buttonStyle(.borderedProminent)
        }
        .padding()
        .background(RoundedRectangle(cornerRadius: 14).fill(Color(UIColor.secondarySystemGroupedBackground)))
    }

    func remoteButton(_ title: String, icon: String?, big: Bool = false, prominent: Bool = false, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let icon = icon { Image(systemName: icon) }
                if big { Text(title).bold() } else { Text(title) }
            }
            .frame(minWidth: big ? 64 : nil, minHeight: big ? 44 : nil)
            .frame(maxWidth: big ? nil : .infinity)
        }
        .buttonStyle(.borderedProminent)
        .tint(prominent ? .blue : .gray)
    }

    func connect() {
        guard let url = baseURL?.appendingPathComponent("health") else { status = "Geçersiz IP"; return }
        status = "Bağlanıyor..."
        var req = URLRequest(url: url)
        req.timeoutInterval = 3
        URLSession.shared.dataTask(with: req) { data, resp, err in
            DispatchQueue.main.async {
                if let err = err { status = "Bağlantı hatası: \(err.localizedDescription)"; connected = false; return }
                let code = (resp as? HTTPURLResponse)?.statusCode ?? 0
                if code == 200 { status = "Bağlandı: \(host)"; connected = true }
                else { status = "Yanıt: \(code)"; connected = false }
            }
        }.resume()
    }

    func sendText() {
        guard let url = baseURL?.appendingPathComponent("send") else { status = "Önce bağlan"; return }
        var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = text.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, err in
            DispatchQueue.main.async { status = err == nil ? "Gönderildi" : "Hata: \(err!.localizedDescription)" }
        }.resume()
    }

    func pasteAndSend() {
        let v = UIPasteboard.general.string ?? ""
        if v.isEmpty { status = "Pano boş"; return }
        text = v; sendText(); status = "Yapıştırıldı/gönderildi"
    }

    func sendKey(_ key: String) {
        guard let url = baseURL?.appendingPathComponent("key") else { status = "Önce bağlan"; return }
        var req = URLRequest(url: url); req.httpMethod = "POST"; req.httpBody = key.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, _ in DispatchQueue.main.async { status = "Tuş: \(key)" } }.resume()
    }

    func sendMouse(dx: Int, dy: Int, click: Bool) {
        guard let base = baseURL else { return }
        var comps = URLComponents(url: base.appendingPathComponent("mouse"), resolvingAgainstBaseURL: false)
        comps?.queryItems = [URLQueryItem(name: "dx", value: String(dx)), URLQueryItem(name: "dy", value: String(dy)), URLQueryItem(name: "click", value: click ? "1" : "0")]
        guard let url = comps?.url else { return }
        var req = URLRequest(url: url); req.httpMethod = "GET"
        URLSession.shared.dataTask(with: req) { _, _, _ in }.resume()
        if click { DispatchQueue.main.async { status = "Tık" } }
    }
}
