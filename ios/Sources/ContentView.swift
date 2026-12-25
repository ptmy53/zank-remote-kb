import SwiftUI
import UIKit

struct ContentView: View {
    @AppStorage("boxHost") private var host: String = "192.168.1.100"
    @State private var text: String = ""
    @State private var status: String = ""
    @State private var lastPoint: CGPoint? = nil

    private var baseURL: URL {
        URL(string: "http://\(host):8765") ?? URL(string: "http://192.168.1.100:8765")!
    }

    var body: some View {
        NavigationView {
            ScrollView {
                VStack(alignment: .leading, spacing: 12) {
                    Group {
                        Text("Box IP / host").font(.caption)
                        TextField("192.168.1.100", text: $host)
                            .textFieldStyle(RoundedBorderTextFieldStyle())
                            .autocapitalization(.none)
                            .disableAutocorrection(true)
                    }

                    TextField("Metin yaz...", text: $text)
                        .textFieldStyle(RoundedBorderTextFieldStyle())

                    HStack {
                        Button("Gönder") { sendText() }.buttonStyle(.borderedProminent)
                        Button("Kopyala") { copyText() }.buttonStyle(.bordered)
                        Button("Yapıştır") { pasteAndSend() }.buttonStyle(.bordered)
                    }

                    HStack {
                        Button("Sil") { sendKey("backspace") }.buttonStyle(.bordered)
                        Button("Enter") { sendKey("enter") }.buttonStyle(.bordered)
                    }

                    Divider().padding(.vertical, 4)
                    Text("Kumanda").font(.headline)
                    HStack {
                        Button("Geri") { sendKey("back") }.buttonStyle(.bordered)
                        Button("Home") { sendKey("home") }.buttonStyle(.bordered)
                        Button("Menü") { sendKey("menu") }.buttonStyle(.bordered)
                        Button("OK") { sendKey("ok") }.buttonStyle(.borderedProminent)
                    }
                    HStack {
                        Spacer()
                        Button("▲") { sendKey("up") }.buttonStyle(.bordered)
                        Spacer()
                    }
                    HStack {
                        Button("◀") { sendKey("left") }.buttonStyle(.bordered)
                        Spacer()
                        Button("▼") { sendKey("down") }.buttonStyle(.bordered)
                        Spacer()
                        Button("▶") { sendKey("right") }.buttonStyle(.bordered)
                    }
                    HStack {
                        Button("Ses -") { sendKey("volume_down") }.buttonStyle(.bordered)
                        Button("Ses +") { sendKey("volume_up") }.buttonStyle(.bordered)
                    }

                    Divider().padding(.vertical, 4)
                    Text("Fare (dokun ve sürükle)").font(.headline)
                    ZStack {
                        RoundedRectangle(cornerRadius: 8).fill(Color.gray.opacity(0.25))
                        Text("Touchpad").foregroundColor(.secondary)
                    }
                    .frame(height: 180)
                    .gesture(DragGesture(minimumDistance: 0)
                        .onChanged { value in
                            if let last = lastPoint {
                                let dx = Int((value.location.x - last.x) * 2)
                                let dy = Int((value.location.y - last.y) * 2)
                                if dx != 0 || dy != 0 {
                                    sendMouse(dx: dx, dy: dy, click: false)
                                }
                            }
                            lastPoint = value.location
                        }
                        .onEnded { _ in lastPoint = nil }
                    )
                    HStack {
                        Button("Tıkla") { sendMouse(dx: 0, dy: 0, click: true) }.buttonStyle(.borderedProminent)
                    }

                    Text(status).font(.footnote).foregroundColor(.secondary)
                }
                .padding()
            }
            .navigationTitle("Zank KB")
        }
        .navigationViewStyle(StackNavigationViewStyle())
    }

    func sendText() {
        let v = text
        guard let url = URL(string: "/send", relativeTo: baseURL) else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.httpBody = v.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, err in
            DispatchQueue.main.async { status = err == nil ? "Gönderildi" : "Hata: \(err!.localizedDescription)" }
        }.resume()
    }

    func copyText() {
        UIPasteboard.general.string = text
        status = "Kopyalandı"
    }

    func pasteAndSend() {
        let v = UIPasteboard.general.string ?? ""
        if !v.isEmpty {
            text = v
            sendText()
            status = "Yapıştırıldı/gönderildi"
        } else {
            status = "Pano boş"
        }
    }

    func sendKey(_ key: String) {
        guard let url = URL(string: "/key", relativeTo: baseURL) else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "POST"
        req.httpBody = key.data(using: .utf8)
        URLSession.shared.dataTask(with: req) { _, _, _ in
            DispatchQueue.main.async { status = "Tuş: \(key)" }
        }.resume()
    }

    func sendMouse(dx: Int, dy: Int, click: Bool) {
        var comps = URLComponents(url: baseURL.appendingPathComponent("mouse"), resolvingAgainstBaseURL: false)
        comps?.queryItems = [
            URLQueryItem(name: "dx", value: String(dx)),
            URLQueryItem(name: "dy", value: String(dy)),
            URLQueryItem(name: "click", value: click ? "1" : "0")
        ]
        guard let url = comps?.url else { return }
        var req = URLRequest(url: url)
        req.httpMethod = "GET"
        URLSession.shared.dataTask(with: req) { _, _, _ in }.resume()
        if click { DispatchQueue.main.async { status = "Tık" } }
    }
}
