import SwiftUI
import Shared

@main
struct PrybarApp: App {
    var body: some Scene {
        WindowGroup { PrybarScreen().ignoresSafeArea() }
    }
}

struct PrybarScreen: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController { IosPhoneKt.prybarScreen() }
    func updateUIViewController(_ controller: UIViewController, context: Context) {}
}
