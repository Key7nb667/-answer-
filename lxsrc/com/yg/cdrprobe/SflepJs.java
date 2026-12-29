package com.yg.cdrprobe;

final class SflepJs {
    static final String JS =
        "(function(){try{" +
        "function tr(s,n){s=String(s==null?'':s);return s.length>n?s.slice(0,n):s;}" +
        "var app=document.querySelector('#app');var vm=app&&app.__vue__;" +
        "if(!vm)return JSON.stringify({err:'no-app',href:location.href});" +
        "var q=[vm],found=null,seen=0;" +
        "while(q.length&&!found&&seen<200){var c=q.shift();seen++;if(c.$options&&c.$options.name==='TestPage'){found=c;break;}var ch=c.$children||[];for(var i=0;i<ch.length;i++)q.push(ch[i]);}" +
        "if(!found)return JSON.stringify({err:'no-TestPage',href:location.href});" +
        "var d=found.$data||{};" +
        "var arr=[];var cl=d.choiceList||[];for(var j=0;j<cl.length&&j<8;j++)arr.push(tr(cl[j],120));" +
        "var o={href:location.href,name:'TestPage',begin:!!d.begin,word:tr(d.word||'',80),choices:arr,isFinishTest:!!d.isFinishTest,vocab:d.vocab,progress:d.progress,showDialogResult:!!d.showDialogResult};" +
        "return JSON.stringify(o);" +
        "}catch(e){return JSON.stringify({err:String(e)});}})()";
}
