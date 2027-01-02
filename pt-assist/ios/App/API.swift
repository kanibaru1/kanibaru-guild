import Foundation
import Security

struct PTMember: Identifiable, Hashable { var id: String; var name: String; var characters: [String] }
struct PTParty: Identifiable, Hashable { var id: String; var name: String; var locked: Bool; var mine: Bool; var members: [PTMember] }
enum PTError: LocalizedError {
    case auth, forbidden, network, invalid
    var errorDescription: String? {
        switch self { case .auth: return "ログインし直してください。"; case .forbidden: return "承認済みメンバー専用です。"; case .network: return "通信に失敗しました。"; case .invalid: return "データを取得できませんでした。" }
    }
}
private enum TokenStore {
    static let base: [String: Any] = [kSecClass as String:kSecClassGenericPassword, kSecAttrService as String:"jp.kanibaru.ptassist", kSecAttrAccount as String:"refresh"]
    static func read() -> String {
        var q = base; q[kSecReturnData as String] = true; q[kSecMatchLimit as String] = kSecMatchLimitOne
        var result: CFTypeRef?
        guard SecItemCopyMatching(q as CFDictionary, &result) == errSecSuccess, let data = result as? Data else {return ""}
        return String(data:data,encoding:.utf8) ?? ""
    }
    static func save(_ value:String) {
        clear(); var q = base
        q[kSecValueData as String] = Data(value.utf8); q[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
        SecItemAdd(q as CFDictionary,nil)
    }
    static func clear() { SecItemDelete(base as CFDictionary) }
}
actor API {
    private let base = "https://mjztimavjgaswmnbilmr.supabase.co"
    private let key = "sb_publishable_kxss0zTeKA0D5ULZXJW4FA_1qx1kzcu"
    private var access = "", refresh = "", expiry = Date.distantPast
    func hasSession() -> Bool { !refresh.isEmpty || !TokenStore.read().isEmpty }
    private func request(_ path: String, method: String = "GET", body: [String: String]? = nil, auth: Bool = false) async throws -> Data {
        guard let url=URL(string:base+path) else { throw PTError.invalid }
        var req=URLRequest(url:url);req.httpMethod=method;req.timeoutInterval=15
        req.setValue(key,forHTTPHeaderField:"apikey");req.setValue("Bearer "+(auth ? access:key),forHTTPHeaderField:"Authorization");req.setValue("application/json",forHTTPHeaderField:"Accept")
        if let body { req.httpBody=try JSONSerialization.data(withJSONObject:body);req.setValue("application/json",forHTTPHeaderField:"Content-Type") }
        let (data,response)=try await URLSession.shared.data(for:req)
        guard let h=response as? HTTPURLResponse else {throw PTError.network}
        if h.statusCode==401 {throw PTError.auth}; if h.statusCode==403 {throw PTError.forbidden}
        guard (200...299).contains(h.statusCode) else {throw PTError.network};return data
    }
    private func object(_ data:Data)throws->[String:Any]{guard let v=try JSONSerialization.jsonObject(with:data) as? [String:Any] else {throw PTError.invalid};return v}
    private func rows(_ path:String)async throws -> [[String:Any]] {let data=try await request("/rest/v1/"+path,auth:true);guard let v=try JSONSerialization.jsonObject(with:data) as? [[String:Any]] else {throw PTError.invalid};return v}
    private func setSession(_ s:[String:Any])throws {
        guard let a=s["access_token"] as? String,let r=s["refresh_token"] as? String,!a.isEmpty,!r.isEmpty else {throw PTError.auth}
        access=a;refresh=r;expiry=Date().addingTimeInterval(s["expires_in"] as? Double ?? 3600);TokenStore.save(r)
    }
    func login(name:String,password:String)async throws {
        let data=try await request("/functions/v1/username-auth",method:"POST",body:["action":"login","username":name,"password":password])
        guard let s=try object(data)["session"] as? [String:Any] else{throw PTError.auth};try setSession(s)
    }
    func logout(){ access="";refresh="";expiry=Date.distantPast;TokenStore.clear() }
    private func ensure()async throws {
        if refresh.isEmpty {refresh=TokenStore.read()};guard !refresh.isEmpty else {throw PTError.auth}
        if access.isEmpty || expiry.timeIntervalSinceNow<60 {
            let data=try await request("/auth/v1/token?grant_type=refresh_token",method:"POST",body:["refresh_token":refresh])
            try setSession(try object(data))
        }
    }
    func snapshot()async throws->[PTParty] {
        try await ensure()
        let me=try object(try await request("/auth/v1/user",auth:true))
        guard let uid=me["id"] as? String,UUID(uuidString:uid) != nil else{throw PTError.auth}
        let profile=try await rows("profiles?select=id,approval_status&id=eq."+uid)
        guard profile.first?["approval_status"] as? String=="approved" else {throw PTError.forbidden}
        let parties=try await rows("guild_parties?select=id,name,member_ids,locked_at&order=created_at.asc")
        let profiles=try await rows("profiles?select=id,display_name&approval_status=eq.approved")
        let guests=try await rows("guest_members?select=id,display_name")
        let rosters=try await rows("arena_rosters?select=user_id,characters")
        var names:[String:String]=[:], chars:[String:[String]]=[:]
        for r in profiles+guests {if let id=r["id"] as? String {names[id]=r["display_name"] as? String ?? "未確認"}}
        for r in rosters {if let id=r["user_id"] as? String {chars[id]=r["characters"] as? [String] ?? []}}
        return parties.compactMap{p in
            guard let id=p["id"] as? String,let ids=p["member_ids"] as? [String] else{return nil}
            var seen=Set<String>()
            let ms=ids.filter{ !$0.isEmpty && seen.insert($0).inserted }.prefix(4).map{ x in PTMember(id:x,name:names[x] ?? "未確認メンバー",characters:chars[x] ?? [])}
            return PTParty(id:id,name:p["name"] as? String ?? "PT",locked:p["locked_at"] is String,mine:ids.contains(uid),members:Array(ms))
        }
    }
}
