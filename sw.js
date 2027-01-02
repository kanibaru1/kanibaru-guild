self.addEventListener('push',event=>{let data={};try{data=event.data?event.data.json():{}}catch{};const title=data.title||'かにばるからのお知らせ';const options={body:data.body||'新しいお知らせがあります。',icon:'./image_7937c46c.jpg',badge:'./image_7937c46c.jpg',data:{url:data.url||'./'},tag:typeof data.tag==='string'&&data.tag.startsWith('kanibaru-party-')?data.tag:'kanibaru-notice'};event.waitUntil(self.registration.showNotification(title,options))});
self.addEventListener('notificationclick',event=>{event.notification.close();const scope=new URL(self.registration.scope);let target=new URL(event.notification.data?.url||'./',scope);if(target.origin!==scope.origin||!target.pathname.startsWith(scope.pathname))target=scope;target=target.href;event.waitUntil(clients.matchAll({type:'window',includeUncontrolled:true}).then(list=>{for(const client of list){if(client.url.startsWith(self.registration.scope)&&'focus'in client){client.navigate(target);return client.focus()}}return clients.openWindow(target)}))});
self.addEventListener('install',event=>self.skipWaiting());
self.addEventListener('activate',event=>event.waitUntil(clients.claim()));
/* Network-first navigation: do not cache any private guild content. */
self.addEventListener('fetch',event=>{
 const req=event.request;
 if(req.mode!=='navigate')return;
 const url=new URL(req.url),scope=new URL(self.registration.scope);
 if(url.origin!==scope.origin||!url.pathname.startsWith(scope.pathname))return;
 event.respondWith(fetch(req).catch(()=>new Response('<!doctype html><html lang="ja"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>かにばる</title><body style="background:#170d13;color:#f8edf0;font:16px system-ui;padding:24px"><h1>かにばる</h1><p>インターネットに接続できません。接続を確認して再読み込みしてください。</p><button onclick="location.reload()">再読み込み</button></body></html>',{status:503,headers:{'Content-Type':'text/html; charset=utf-8','Cache-Control':'no-store'}})));
});
