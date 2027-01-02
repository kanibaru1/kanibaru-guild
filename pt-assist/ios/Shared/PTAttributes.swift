import ActivityKit
import Foundation

struct PTAttributes: ActivityAttributes {
    struct ContentState: Codable, Hashable {
        struct Row: Codable, Hashable {
            var name: String
            var character: String
        }
        var title: String
        var locked: Bool
        var round: Int
        var rows: [Row]
    }
    var partyID: String
}
