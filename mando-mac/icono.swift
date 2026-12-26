// Dibuja el icono de la app a 1024 px. Uso: icono <salida.png>
import SwiftUI
import AppKit

// Combinación «Bosque», la misma que en Mando.swift.
let pine = Color(red: 0.078, green: 0.188, blue: 0.165)
let greens = LinearGradient(colors: [Color(red: 0.231, green: 0.373, blue: 0.329), pine], startPoint: .top, endPoint: .bottom)
let mustard = LinearGradient(colors: [Color(red: 0.98, green: 0.82, blue: 0.44), Color(red: 0.93, green: 0.70, blue: 0.24)],
                             startPoint: .top, endPoint: .bottom)

/// La base de los iconos de macOS: 824 px en un lienzo de 1024, con sombra y un filo de luz arriba.
struct Tile<Content: View>: View {
    let fill: LinearGradient
    @ViewBuilder let content: Content
    var body: some View {
        let shape = RoundedRectangle(cornerRadius: 186, style: .continuous)
        ZStack { shape.fill(fill); content }
            .frame(width: 824, height: 824)
            .clipShape(shape)
            .overlay(shape.strokeBorder(LinearGradient(colors: [.white.opacity(0.38), .white.opacity(0.04)],
                                                       startPoint: .top, endPoint: .bottom), lineWidth: 5))
            .shadow(color: .black.opacity(0.32), radius: 18, y: 12)
            .frame(width: 1024, height: 1024)
    }
}

struct Chevron: View {
    let angle: Double, size: CGFloat, weight: CGFloat
    var body: some View {
        Path { p in
            p.move(to: CGPoint(x: 0, y: size / 2)); p.addLine(to: CGPoint(x: size / 2, y: 0))
            p.addLine(to: CGPoint(x: size, y: size / 2))
        }
        .stroke(pine, style: StrokeStyle(lineWidth: weight, lineCap: .round, lineJoin: .round))
        .frame(width: size, height: size / 2)
        .rotationEffect(.degrees(angle))
    }
}

func around(_ i: Int, _ r: CGFloat) -> CGSize {
    [CGSize(width: 0, height: -r), CGSize(width: r, height: 0), CGSize(width: 0, height: r), CGSize(width: -r, height: 0)][i]
}

/// Un solo aro mostaza: la cruceta, lo más reconocible de un mando.
struct Ring: View {
    var body: some View {
        Tile(fill: greens) {
            Circle().fill(mustard).frame(width: 600).shadow(color: .black.opacity(0.45), radius: 22, y: 14)
            ForEach(0..<4) { i in Chevron(angle: Double(i) * 90, size: 92, weight: 30).offset(around(i, 219)) }
            Circle().fill(pine).frame(width: 264)
            Circle().strokeBorder(.white.opacity(0.14), lineWidth: 5).frame(width: 264)
        }
    }
}

@MainActor func png(_ view: some View, _ path: String) {
    let r = ImageRenderer(content: view)
    r.scale = 1
    let rep = NSBitmapImageRep(cgImage: r.cgImage!)
    try! rep.representation(using: .png, properties: [:])!.write(to: URL(fileURLWithPath: path))
}

@main enum Main {
    @MainActor static func main() { png(Ring(), CommandLine.arguments[1]) }
}
