import Cocoa
import InputMethodKit

final class AppDelegate: NSObject, NSApplicationDelegate {
    private var server: IMKServer?

    func applicationDidFinishLaunching(_ notification: Notification) {
        RoundstageStore.bootstrapDefaults()

        let bundle = Bundle.main
        let connectionName = bundle.object(forInfoDictionaryKey: "InputMethodConnectionName") as? String
            ?? "RoundstageInputMethod_Connection"
        let bundleIdentifier = bundle.bundleIdentifier ?? "com.roundstage.inputmethod.mac"
        server = IMKServer(name: connectionName, bundleIdentifier: bundleIdentifier)

        if CommandLine.arguments.contains("--settings") {
            SettingsWindowController.shared.show()
        }
    }
}
