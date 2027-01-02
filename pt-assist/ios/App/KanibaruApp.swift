import SwiftUI
import Combine
import ActivityKit

@main struct KanibaruApp: App {
    var body: some Scene { WindowGroup { AssistView() } }
}
@MainActor final class AssistModel: ObservableObject {
    let api=API()
    @Published var parties:[PTParty]=[]
    @Published var signedIn=false, busy=false
    @Published var selected="", round = -1, status=""
    @Published var live=false
    var party:PTParty? { selected.isEmpty ? parties.first(where:{$0.mine}) : parties.first(where:{$0.id==selected}) }
    func initialize() async { signedIn=await api.hasSession();live = !Activity<PTAttributes>.activities.isEmpty;if signedIn {await reload()} }
    func login(_ name:String,_ pass:String) async {
        guard !busy,!name.isEmpty,!pass.isEmpty else{return};busy=true;defer{busy=false}
        do {try await api.login(name:name,password:pass);parties=try await api.snapshot();signedIn=true;status="ログインしました。"}
        catch {await api.logout();signedIn=false;parties=[];status=error.localizedDescription}
    }
    func reload() async {
        guard signedIn,!busy else{return};busy=true;defer{busy=false}
        do {parties=try await api.snapshot();if !selected.isEmpty && !parties.contains(where:{$0.id==selected}){selected=""};status="更新しました。";if live{await publish(start:false)}}
        catch PTError.auth {await invalidate("ログインし直してください。")}
        catch PTError.forbidden {await invalidate("承認済みメンバー専用です。")}
        catch {status="通信失敗・前回の情報"}
    }
    private func invalidate(_ reason:String)async { await stop();await api.logout();signedIn=false;parties=[];status=reason }
    func logout()async {guard !busy else{return};await invalidate("ログアウトしました。")}
    func publish(start:Bool)async {
        guard signedIn,let p=party else{await stop();status="表示するPTを選択してください。";return}
        let rows=p.members.prefix(4).map{ m in PTAttributes.ContentState.Row(name:String(m.name.prefix(40)),character:round>=0 && round<m.characters.count ? String(m.characters[round].prefix(40)) : "") }
        let state=PTAttributes.ContentState(title:String(p.name.prefix(40)),locked:p.locked,round:round,rows:rows)
        let content=ActivityContent(state:state,staleDate:Date().addingTimeInterval(300))
        for a in Activity<PTAttributes>.activities where a.attributes.partyID != p.id {await a.end(nil,dismissalPolicy:.immediate)}
        if let a=Activity<PTAttributes>.activities.first(where:{$0.attributes.partyID==p.id}) {await a.update(content);live=true;return}
        guard start || live else{return}
        guard ActivityAuthorizationInfo().areActivitiesEnabled else{status="Live Activitiesを設定で許可してください。";live=false;return}
        do {_=try Activity<PTAttributes>.request(attributes:PTAttributes(partyID:p.id),content:content,pushType:nil);live=true;status="Live Activityを開始しました。"}
        catch {live=false;status="開始できませんでした。"}
    }
    func stop()async {for a in Activity<PTAttributes>.activities {await a.end(nil,dismissalPolicy:.immediate)};live=false}
}
struct AssistView:View {
    @StateObject private var model=AssistModel()
    @Environment(\.scenePhase) private var scene
    @State private var username="",password=""
    private let timer=Timer.publish(every:30,on:.main,in:.common).autoconnect()
    var body:some View {
        NavigationStack {
            ScrollView {
                VStack(alignment:.leading,spacing:14) {
                    Text("かにばる PT").font(.largeTitle.bold())
                    Text("Dynamic Island・ロック画面にPTを表示します。").foregroundStyle(.secondary)
                    if !model.signedIn {
                        TextField("サイトのユーザー名",text:$username).textInputAutocapitalization(.never).autocorrectionDisabled()
                        SecureField("パスワード",text:$password)
                        Button("ログイン"){let p=password;password="";Task{await model.login(username,p)}}.buttonStyle(.borderedProminent).disabled(model.busy||username.isEmpty||password.isEmpty)
                    } else {
                        Picker("表示するPT",selection:$model.selected) {
                            Text("自分のPT").tag("")
                            ForEach(model.parties){ p in Text(p.name+(p.mine ? "（所属）":"")).tag(p.id) }
                        }
                        Picker("表示ラウンド",selection:$model.round){Text("名前").tag(-1);ForEach(0..<4){ i in Text("\(i+1)戦").tag(i)}}.pickerStyle(.segmented)
                        if let party=model.party {
                            Text(party.name).font(.title2.bold())
                            ForEach(party.members){m in
                                HStack{Text(m.name);Spacer();if model.round>=0 && model.round<m.characters.count{Text(m.characters[model.round]).font(.caption).foregroundStyle(.secondary)}}
                            }
                            Text(party.locked ? "確定済み":"未確定").font(.caption)
                        }else{Text("所属PTがありません。")}
                        Button("Dynamic Islandに表示"){Task{await model.publish(start:true)}}.buttonStyle(.borderedProminent).disabled(model.party==nil||model.busy)
                        Button("表示を終了"){Task{await model.stop()}}.disabled(!model.live)
                        Button("最新情報に更新"){Task{await model.reload()}}.disabled(model.busy)
                        Button("ログアウト",role:.destructive){Task{await model.logout()}}.disabled(model.busy)
                    }
                    Text(model.status).font(.caption).foregroundStyle(.secondary)
                    Text("ゲーム画面を改変しません。アプリがバックグラウンドの間は表示が更新されない場合があります。").font(.caption).foregroundStyle(.secondary)
                }.padding().textFieldStyle(.roundedBorder)
            }.navigationTitle("PTアシスト").navigationBarTitleDisplayMode(.inline)
        }
        .task{await model.initialize()}
        .onChange(of:scene){phase in if phase == .active{Task{await model.reload()}}}
        .onChange(of:model.selected){_ in if model.live{Task{await model.publish(start:false)}}}
        .onChange(of:model.round){_ in if model.live{Task{await model.publish(start:false)}}}
        .onReceive(timer){_ in if scene == .active{Task{await model.reload()}}}
    }
}
