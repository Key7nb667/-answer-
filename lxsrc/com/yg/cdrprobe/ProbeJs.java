package com.yg.cdrprobe;

final class ProbeJs {
    static final String JS =
        "(function(){try{" +
        "var o={};" +
        "o.href=String(location.href);" +
        "o.title=String(document.title||'');" +
        "o.ready=String(document.readyState||'');" +
        "function tr(s,n){s=String(s==null?'':s);return s.length>n?s.slice(0,n)+'…':s;}" +
        "try{var raw=localStorage.getItem('CDR_USER_SESSION');if(raw){var j=JSON.parse(raw);o.sessionKeys=Object.keys(j);o.hasToken=!!j.token;o.hasUcd=(j.ucd!=null);}}catch(e){}" +
        "try{var lv={};['TASK_TYPE','RELEASE_ID','TASK_ID','CONTEST_TYPE','PAGE_TITLE','TOPIC_DATA'].forEach(function(k){try{var v=localStorage.getItem(k);if(v!=null)lv[k]=tr(v,1500);}catch(e){}});o.lsVals=lv;}catch(e){}" +
        "var app=document.querySelector('#app');var vm=app&&app.__vue__;o.hasVue=!!vm;o.hasApi=!!(vm&&vm.$api);" +
        "var found=null;var comps=[];var seen=0;var foundCompName='';" +
        "if(vm){try{var r=vm.$route;if(r)o.route={path:r.path,name:r.name,fullPath:r.fullPath,params:r.params,query:r.query};}catch(e){}" +
        " try{var q=[vm];while(q.length&&seen<300){var c=q.shift();seen++;var d=c.$data||{};var ks=Object.keys(d);var nm=(c.$options&&c.$options.name)||'';if(ks.length)comps.push(nm+':'+ks.join(','));if(!found&&d.topicData&&typeof d.topicData==='object'){found=d.topicData;foundCompName=nm;}var ch=c.$children||[];for(var i=0;i<ch.length&&q.length<300;i++)q.push(ch[i]);}" +
        "  o.comps=comps.slice(0,25);" +
        "  if(found){try{o.topicFull=tr(JSON.stringify(found,function(k,v){if(typeof v==='function')return undefined;if(typeof v==='string'&&v.length>800)return v.slice(0,800)+'…';return v;}),7000);}catch(e){o.topicFull='ERR:'+e;}o.topicComp=foundCompName;o.topicKeys=Object.keys(found).slice(0,80);}" +
        " }catch(e){o.vueErr=String(e);}}" +
        "try{var fs=[];var fr2=document.querySelectorAll('iframe');for(var j=0;j<fr2.length;j++){var s0=fr2[j].src||fr2[j].getAttribute('src')||'';if(s0)fs.push(tr(s0,300));}if(fs.length)o.frameSrcs=fs.slice(0,5);}catch(e){}" +
        "try{var cnt={};var sels=['.cjw-topic','.cjw-option-li','.cjw-options .cjw-option-li','.cjw-button-submit','input','textarea','button','.cjw-topic-spell-input','.cjw-option-text'];for(var k=0;k<sels.length;k++){try{cnt[sels[k]]=document.querySelectorAll(sels[k]).length;}catch(e){}}o.counts=cnt;}catch(e){}" +
        "try{var btn=[];var ns=document.querySelectorAll('button, [role=\"button\"], a, .cjw-button, .cjw-button-submit');for(var b=0;b<ns.length&&btn.length<30;b++){var t=(ns[b].innerText||'').replace(/\\s+/g,' ').trim();if(t&&t.length<60)btn.push(t);}if(btn.length)o.buttons=btn;}catch(e){}" +
        "try{var h='';var el=document.querySelector('.cjw-topic')||document.querySelector('.topic-exam-contest')||document.querySelector('.cjw-topic-shell');if(el)h=el.outerHTML;else h=(document.body&&document.body.innerHTML)||'';o.html=tr(h,5000);}catch(e){}" +
        "var txt=(document.body&&document.body.innerText)||'';o.bodyLen=txt.length;o.body=tr(txt.replace(/\\s+/g,' '),1500);" +
        "try{" +
        " var ls=window.localStorage;" +
        " var tok=ls.getItem('CDR_USER_TOKEN')||'';" +
        " if(tok)o.tok=tok;" +
        " var sess=ls.getItem('CDR_USER_SESSION')||'';" +
        " if(sess)o.sess=tr(sess,4000);" +
        " var li=window.sessionStorage.getItem('CDR_LOGIN_INFO')||'';" +
        " if(li)o.li=tr(li,1000);" +
        " o.loc=tr(String(location.href),500);" +
        " var mm=(location.search||'').match(/[?&]state=([^&#]*)/);" +
        " if(mm)o.state=decodeURIComponent(mm[1]);" +
        "}catch(e){}" +
        "o.fp=o.href+'|'+o.title+'|'+o.bodyLen+'|'+(o.route?o.route.fullPath:'')+'|'+(found&&found.topic_code||'')+'|'+JSON.stringify(o.counts||{})+'|'+o.body.replace(/[0-9]/g,'#').slice(0,100);" +
        "return JSON.stringify(o);" +
        "}catch(e){return JSON.stringify({err:String(e)});}})()";
}
