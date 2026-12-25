import SwiftUI
import UIKit

struct ContentView: View {
    @State private var text = ""
    @State private var clipboardText = ""
    
    // Replace with the Android box's IP, e.g. "192.168.1.100"
    private let baseURL: URL = {
        let host = "192.168.1.100"
        return URL(string: "http://\(host):8765")!
    }()
    
    var body: some View {
        VStack(spacing: 12) {
            TextField("Metin", text: $text)
                .textFieldStyle(RoundedBorderTextFieldStyle())
            
            HStack {
                Button("Gönder") { send(text) }
                Button("Kopyala") { copyToClipboard() }
                Button("Yapıştır") { pasteFromClipboard() }
            }
            
            HStack {
                Button("Geri") { sendKey("back") }
                Button("Çıkış") { sendKey("menu") }
                Button("Ses") { sendKey("sound") }
                Button("Kanal") { sendKey("channel") }
                Button("OK") { sendKey("ok") }
            }
            
            HStack {
                Button("↑") { sendKey("up") }
                Button("↓") { sendKey("down") }
                Button("←") { sendKey("left") }
                Button("→") { sendKey("right") }
            }
        }
        .padding()
    }
    
    func send(_ s: String) {
        var request = URLRequest(url: baseURL.appendingPathComponent("send"))
        request.httpMethod = "POST"
        request.setValue("text/plain", forHTTPHeaderField: "Content-Type")
        request.httpBody = s.data(using: .utf8)
        URLSession.shared.dataTask(with: request) { _ in }.resume()
    }
    
    func copyToClipboard() {
        UIPasteboard.general.string = text
    }
    
    func pasteFromClipboard() {
        let s = UIPasteboard.general.string ?? ""
        if !s.isEmpty { send(s) }
    }
    
    func sendKey(_ key: String) {
        var request = URLRequest(url: baseURL.appendingPathComponent("key"))
        request.httpMethod = "POST"
        request.httpBody = key.data(using: .utf8)
        URLSession.shared.dataTask(with: request) { _ in }.resume()
    }
}
