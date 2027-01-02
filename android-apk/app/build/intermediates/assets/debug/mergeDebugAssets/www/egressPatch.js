/* Chanwan Shiguang Royal · v263 Egress Guard & LIBRA/LUNA Split Core */
(function(g){
  'use strict';
  if(!g||g.__CW_V220_EGRESS_GUARD__)return;
  g.__CW_V220_EGRESS_GUARD__=true;
  try{
    localStorage.setItem('cw_luna_auto_on_v215','0');
    localStorage.setItem('cw_luna_auto_cloud_sync_on','0');
    localStorage.setItem('cw_libra_auto_on_v213','0');
  }catch(_){}
  var st={ver:'Royal · v263',quotaBlockedUntil:0,manualMediaUntil:0,blockedMediaGets:0};
  g.__cwEgressGuard220=st;
  g.__cwGrantManualLunaWindow220=function(ms){st.manualMediaUntil=Date.now()+(ms>0?ms:35000);};
  if(typeof document!=='undefined'){
    var onMan=function(ev){
      try{
        if(!ev||!ev.isTrusted)return;
        var b=ev.target&&ev.target.closest?ev.target.closest('button,a,[role="button"],label'):null;
        if(!b)return;
        var s=(b.id||'')+' '+(b.className||'')+' '+(b.textContent||'');
        if(/pullCouplePhotos|cloudFullRestore|LUNA|사진|영상|동영상|음성|앨범|복구|가져오기|恢复|相册|视频|语音/i.test(s)){
          g.__cwGrantManualLunaWindow220(40000);
        }
      }catch(_){}
    };
    document.addEventListener('pointerdown',onMan,true);
    document.addEventListener('click',onMan,true);
  }
  if(typeof g.fetch==='function'){
    var nf=g.fetch.bind(g);
    g.fetch=async function(input,init){
      var u='',m='GET';
      try{
        u=typeof input==='string'?input:((input&&input.url)||String(input||''));
        m=((init&&init.method)||(input&&input.method)||'GET').toUpperCase();
      }catch(_){}
      var isSb=/supabase\.(co|in)/i.test(u);
      var isOta=/cw_ota_gz_/i.test(u);
      var isMediaVault=/(\/storage\/v1\/object\/|__vm__|kind=eq\.media)/i.test(u);
      var isChatTextRealtime=/(couple_sync_events.*kind=neq\.media|realtime\/v1|chat_msg|delivered|presence)/i.test(u)&&!isMediaVault;
      var manOpen=Date.now()<st.manualMediaUntil||!!(g.__cwForceDeepVaultRestore||g.__cwPullAllInFlightV73);
      if(isSb&&!isOta&&!isChatTextRealtime&&Date.now()<st.quotaBlockedUntil&&!manOpen){
        if(m==='GET')st.blockedMediaGets++;
        return new Response(null,{status:st.quotaStatus||429,headers:{'Retry-After':String(Math.max(1,Math.ceil((st.quotaBlockedUntil-Date.now())/1000)))}});
      }
      if(isSb&&isMediaVault&&m==='GET'&&!manOpen){
        var nowEg225=Date.now();
        var liveChatMedia225=(typeof g.__cwLastChatSendTs==='number'&&(nowEg225-g.__cwLastChatSendTs)<240000)
          ||(typeof g.__cwLastChatActivityTs==='number'&&(nowEg225-g.__cwLastChatActivityTs)<240000)
          ||!!g.__cwTargetedChatMediaPull225
          ||/__vm__cm_msg_/i.test(u);
        if(!liveChatMedia225){
          st.blockedMediaGets++;
          return new Response('[]',{status:200,headers:{'Content-Type':'application/json'}});
        }
      }
      var res=await nf(input,init);
      if(isSb&&res&&(res.status===402||res.status===429)){
        st.quotaStatus=res.status;
        st.quotaBlockedUntil=Date.now()+(res.status===402?60000:Math.max(1,Math.min(600,Number(res.headers?.get('Retry-After'))||30))*1000);
      }
      return res;
    };
  }
  var MEDIA_KEYS={'photoUrl':1,'videoUrl':1,'audioUrl':1,'photoUrls':1,'dataUrl':1,'videoPosterUrl':1,'thumbUrl':1};
  g.__cwExtractLibraTextOnly220=function(raw){
    if(!raw||typeof raw!=='object')return raw;
    try{
      var s=JSON.stringify(raw,function(k,v){
        if(k==='customVoices'||k==='jingchanVoices')return {};
        if(MEDIA_KEYS[k]&&typeof v==='string'&&v.indexOf('data:')===0)return '';
        if(k==='photoUrls'&&Array.isArray(v))return [];
        if(typeof v==='string'&&v.length>4096&&/^data:(image|video|audio)\//i.test(v))return '';
        return v;
      });
      var out=JSON.parse(s);
      if(Array.isArray(out.albums)){
        out.albums=out.albums.map(function(a){
          if(!a||typeof a!=='object')return a;
          var c=Object.assign({},a);delete c.dataUrl;delete c.videoPosterUrl;return c;
        });
      }
      if(Array.isArray(out.voiceLetters)){
        out.voiceLetters=out.voiceLetters.map(function(vl){
          if(!vl||typeof vl!=='object')return vl;
          var c=Object.assign({},vl);delete c.audioUrl;return c;
        });
      }
      out.__libraTextOnlyV220=true;
      return out;
    }catch(_){return raw;}
  };
})(typeof window!=='undefined'?window:globalThis);