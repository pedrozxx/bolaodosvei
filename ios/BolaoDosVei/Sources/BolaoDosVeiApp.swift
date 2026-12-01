import SwiftUI

@main
struct BolaoDosVeiApp: App {
    @StateObject private var viewModel = BolaoViewModel()
    @Environment(\.scenePhase) private var scenePhase
    @State private var cameFromBackground = false

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(viewModel)
                .preferredColorScheme(viewModel.activeTheme.isLightTheme ? .light : .dark)
        }
        // Em segundo plano o iOS já congela o app (e o laço junto); ao voltar, atualiza na hora em vez de
        // esperar até 60 s pelo próximo ciclo do laço.
        // Só a volta do segundo plano conta: .active também vem de .inactive (Central de Controle, Face ID,
        // alerta de permissão), que não deixa o dado velho.
        .onChange(of: scenePhase) { phase in
            if phase == .background {
                cameFromBackground = true
            } else if phase == .active && cameFromBackground {
                cameFromBackground = false
                viewModel.appBecameActive()
            }
        }
    }
}
