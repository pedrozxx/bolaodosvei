import SwiftUI

@main
struct BolaoDosVeiApp: App {
    @StateObject private var viewModel = BolaoViewModel()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            ContentView()
                .environmentObject(viewModel)
                .preferredColorScheme(.dark)
        }
        // Em segundo plano o iOS já congela o app (e o laço junto); ao voltar, atualiza na hora em vez de
        // esperar até 60 s pelo próximo ciclo do laço.
        .onChange(of: scenePhase) { phase in
            if phase == .active { viewModel.appBecameActive() }
        }
    }
}
