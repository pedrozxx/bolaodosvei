import SwiftUI
import UIKit
import UIKit.UIGestureRecognizerSubclass

/// Troca de tema que nasce do toque, como no Android (ThemeReveal.kt): a foto da janela fica por cima da tela nova,
/// recortada por um círculo que cresce a partir do último toque (0,45 s, cubic-bezier(0.2, 0, 0, 1)).
/// Com Reduzir Movimento vira um fade de 0,15 s. Sem a foto, a troca é seca como antes: o tema muda de qualquer jeito.
enum ThemeReveal {
    /// A comemoração do clube começa quando a revelação termina.
    static let duration: TimeInterval = 0.45

    static func change(reduceMotion: Bool, _ apply: () -> Void) {
        guard let window = keyWindow, let shot = window.snapshotView(afterScreenUpdates: false) else {
            apply()
            return
        }
        shot.isUserInteractionEnabled = false
        window.addSubview(shot)
        apply()

        if reduceMotion {
            UIView.animate(withDuration: 0.15, animations: { shot.alpha = 0 }, completion: { _ in shot.removeFromSuperview() })
            return
        }
        let bounds = window.bounds
        let c = TouchTracker.last ?? CGPoint(x: bounds.midX, y: bounds.midY)
        let radius = hypot(max(c.x, bounds.width - c.x), max(c.y, bounds.height - c.y))
        // A foto aparece fora do círculo: a tela inteira menos o círculo (regra par-ímpar)
        func hole(_ r: CGFloat) -> CGPath {
            let path = UIBezierPath(rect: bounds)
            path.append(UIBezierPath(ovalIn: CGRect(x: c.x - r, y: c.y - r, width: 2 * r, height: 2 * r)))
            return path.cgPath
        }
        let mask = CAShapeLayer()
        mask.fillRule = .evenOdd
        mask.path = hole(radius)
        shot.layer.mask = mask

        let grow = CABasicAnimation(keyPath: "path")
        grow.fromValue = hole(0.5)
        grow.toValue = hole(radius)
        grow.duration = duration
        grow.timingFunction = CAMediaTimingFunction(controlPoints: 0.2, 0, 0, 1)
        CATransaction.begin()
        CATransaction.setCompletionBlock { shot.removeFromSuperview() }
        mask.add(grow, forKey: "revelar")
        CATransaction.commit()
    }

    /// Instala, uma vez, o vigia que guarda onde foi o último toque (é dali que a cor nova nasce).
    static func trackTouches() {
        guard let window = keyWindow, !(window.gestureRecognizers ?? []).contains(where: { $0 is TouchTracker }) else { return }
        let tracker = TouchTracker()
        tracker.cancelsTouchesInView = false
        tracker.delaysTouchesBegan = false
        tracker.delaysTouchesEnded = false
        window.addGestureRecognizer(tracker)
    }

    /// Tira o vigia ao sair do seletor: posição de toque não fica sendo anotada nas outras telas.
    static func stopTrackingTouches() {
        keyWindow?.gestureRecognizers?.filter { $0 is TouchTracker }.forEach { keyWindow?.removeGestureRecognizer($0) }
        TouchTracker.last = nil
    }

    private static var keyWindow: UIWindow? {
        UIApplication.shared.connectedScenes.compactMap { ($0 as? UIWindowScene)?.keyWindow }.first
    }
}

/// Anota a posição do toque e desiste na hora: não reconhece nem atrapalha gesto nenhum.
private final class TouchTracker: UIGestureRecognizer {
    static var last: CGPoint?

    override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
        Self.last = touches.first?.location(in: view)
        state = .failed
    }
}
