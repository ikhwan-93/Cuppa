import SwiftUI
import UIKit

/// Doc 01 §Tactile surfaces: every platform blurs the backdrop behind a glass
/// face by 24 units and none of them boosts saturation. A native glass face is
/// therefore a `UIBlurEffect` plus the face's controlled fill, a 1-unit rim and
/// a 1-unit top specular.
struct CuppaBlur: UIViewRepresentable {
    var style: UIBlurEffect.Style = .systemUltraThinMaterialDark

    func makeUIView(context: Context) -> UIVisualEffectView {
        let view = UIVisualEffectView(effect: UIBlurEffect(style: style))
        view.backgroundColor = .clear
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ view: UIVisualEffectView, context: Context) {
        view.effect = UIBlurEffect(style: style)
    }
}

/// The five glass elevations doc 01 defines. A role owns its radius, its fill,
/// and its shadow; nothing else in the app picks a glass colour by hand.
enum CuppaGlassRole {
    /// E1, ordinary card.
    case surface
    /// E2, focused content.
    case raised
    /// E2 on the featured card, which is one step rounder.
    case featured
    /// E3, modal only.
    case overlay
    /// The floating nav bar. A floating face carries a controlled fill so
    /// scrolling content cannot change its colour.
    case pill

    var radius: CGFloat {
        switch self {
        case .surface, .raised: CuppaShapes.card
        case .featured: CuppaShapes.featured
        case .overlay: CuppaShapes.overlay
        case .pill: CuppaShapes.pill
        }
    }

    var fill: Color {
        switch self {
        case .surface: CuppaPalette.surfaceFill
        case .raised, .featured: CuppaPalette.raisedFill
        case .overlay: CuppaPalette.overlayFill
        case .pill: CuppaPalette.pillFill
        }
    }

    var shape: AnyShape {
        radius >= CuppaShapes.pill
            ? AnyShape(Capsule(style: .continuous))
            : AnyShape(RoundedRectangle(cornerRadius: radius, style: .continuous))
    }

    var shadowRadius: CGFloat {
        switch self {
        case .surface: 3
        case .raised, .featured: 6
        case .overlay: 12
        case .pill: 20
        }
    }

    var shadowY: CGFloat {
        switch self {
        case .surface: 2
        case .raised, .featured: 4
        case .overlay: 8
        case .pill: 10
        }
    }

    var shadowAlpha: Double {
        switch self {
        case .surface: 0.22
        case .raised, .featured: 0.28
        case .overlay: 0.36
        case .pill: 0.45
        }
    }
}

private struct CuppaGlassFace: View {
    let role: CuppaGlassRole

    var body: some View {
        ZStack {
            CuppaBlur()
            role.fill
        }
        // The top specular sits inside the shape, never as a straight bar
        // across a capsule's rounded ends.
        .overlay(alignment: .top) {
            Rectangle()
                .fill(Color.white.opacity(0.22))
                .frame(height: 1)
                .padding(.horizontal, role.radius >= CuppaShapes.pill ? 18 : role.radius * 0.6)
        }
        .clipShape(role.shape)
        .overlay {
            role.shape.stroke(CuppaPalette.glassLine, lineWidth: 1)
        }
        .compositingGroup()
        .shadow(color: .black.opacity(role.shadowAlpha), radius: role.shadowRadius, y: role.shadowY)
    }
}

extension View {
    /// The one way to draw a glass face. `role` picks face, radius and shadow.
    func cuppaGlass(_ role: CuppaGlassRole = .surface) -> some View {
        background { CuppaGlassFace(role: role) }
    }

    /// Paints the navy canvas behind a screen. NavigationStack, List and Form
    /// each install an opaque system background in dark mode, so every screen
    /// root paints the canvas itself; the outer ZStack alone is covered.
    func cuppaBackdrop() -> some View {
        background { CanvasBackdrop().ignoresSafeArea() }
    }
}

/// Press feedback from doc 01: scale to 0.98 over 100 ms with the standard
/// ease, no reflow, plus a small face highlight. Used by every tappable glass
/// control, card and nav item.
struct CuppaPressStyle: ButtonStyle {
    var scale: CGFloat = 0.98
    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .scaleEffect(configuration.isPressed ? scale : 1)
            .brightness(configuration.isPressed ? 0.06 : 0)
            .opacity(configuration.isPressed ? 0.92 : 1)
            .animation(.easeOut(duration: 0.10), value: configuration.isPressed)
    }
}

/// The canvas: a vertical navy gradient with the reference's three ambient
/// pools. Drawn once behind everything and never scrolled, so the light stays
/// still while content moves — the same arrangement as the web's fixed
/// `body::before` layer.
struct CanvasBackdrop: View {
    var body: some View {
        // A plain gradient view, not a `Canvas(opaque: true)`: on device the
        // opaque Canvas painted black outside the simulator and the system
        // NavigationStack background hid it. A layered gradient plus blurred
        // radial glows is the same navy ramp and three pools, and paints in
        // every context.
        ZStack {
            LinearGradient(
                colors: [CuppaPalette.canvasTop, CuppaPalette.canvas],
                startPoint: .top,
                endPoint: .bottom
            )
            GeometryReader { proxy in
                let size = proxy.size
                ZStack {
                    ForEach(CuppaPalette.ambientPools.indices, id: \.self) { index in
                        let pool = CuppaPalette.ambientPools[index]
                        Circle()
                            .fill(
                                RadialGradient(
                                    stops: [
                                        .init(color: pool.color.opacity(pool.alpha), location: 0),
                                        .init(color: pool.color.opacity(0), location: pool.stop),
                                        .init(color: pool.color.opacity(0), location: 1),
                                    ],
                                    center: .center,
                                    startRadius: 0,
                                    endRadius: pool.radiusY * size.height
                                )
                            )
                            .frame(width: pool.radiusX * size.width * 2,
                                   height: pool.radiusY * size.height * 2)
                            .blur(radius: 18)
                            .position(x: pool.centerX * size.width, y: pool.centerY * size.height)
                    }
                }
                .frame(width: size.width, height: size.height)
                .clipped()
            }
        }
        .background(CuppaPalette.canvas)
        .ignoresSafeArea()
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}
