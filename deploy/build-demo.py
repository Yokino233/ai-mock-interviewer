"""Build isolated demo without changing development data or local credentials."""
from pathlib import Path
import re, sys, tempfile, os, shutil, subprocess as sp, secrets, json, time, socket, urllib.request, zipfile
root=Path(__file__).resolve().parents[1]
ui=Path(os.getenv("DEMO_UI",str(root/'frontend'))).resolve()
target=Path(sys.argv[1]).resolve() if len(sys.argv)>1 else root/'backend/target/offline-demo'
target.mkdir(exist_ok=True,parents=True)
def run(args,wd):sp.run(list(map(str,args)),cwd=wd,check=True,timeout=240)
with tempfile.TemporaryDirectory(dir=target.parent,prefix='demo-') as temp:
    work=Path(temp)
    p=(root/'backend/pom.xml').read_text('utf8')
    ix=p.index('<artifactId>h2</artifactId>')
    (work/'pom.xml').write_text(p[:ix]+p[ix:].replace('<scope>test</scope>','<scope>runtime</scope>',1),encoding='utf8')
    shutil.copytree(root/'backend/src/main/java',work/'src/main/java')
    res=work/'src/main/resources'
    res.mkdir(parents=True)
    (res/'application.yml').write_text('''server:
  address: 127.0.0.1
  port: 8181
spring:
  datasource:
    url: jdbc:h2:mem:offline;MODE=MySQL;DB_CLOSE_DELAY=-1
    username: sa
    password: ${random.uuid}
  jpa:
    open-in-view: false
    hibernate:
      ddl-auto: create
app:
  knowledge-base-dir: ./knowledge-base
  auth:
    jwt-secret: ${random.uuid}-${random.uuid}
  dashscope:
    api-key: ""
    speech-api-key: ""
''',encoding='utf8')
    (work/'src/main/java/com/softlab/interviewer/controller/DemoRoutes.java').write_text('''package com.softlab.interviewer.controller;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
@Controller public class DemoRoutes {
    @GetMapping({"/login","/interview","/report","/report/{id}","/growth","/questions","/settings"})
    public String view(){return "forward:/index.html";}
}''',encoding='utf8')
    run(['node',ui/'node_modules/vite/bin/vite.js','build','--outDir',res/'static'],ui)
    index=res/'static/index.html'
    html=index.read_text('utf8')
    index.write_text(re.sub(r'<link[^>]*fonts\.g(?:oogleapis|static)\.com[^>]*>','',html),encoding='utf8')
    mvn=os.getenv('MVN_LAB') or shutil.which('mvn.cmd') or shutil.which('mvn')
    if not mvn:raise SystemExit('Set MVN_LAB to Maven executable')
    run([mvn,'-q',*(['-o'] if os.getenv('DEMO_OFFLINE_BUILD') else []),'-Dmaven.test.skip=true','package'],work)
    output=work/'demo'
    output.mkdir()
    shutil.copyfile(next((work/'target').glob('ai-mock-*.jar')),output/'zhimian.jar')
    shutil.copytree(root/'knowledge-base',output/'knowledge-base',ignore=shutil.ignore_patterns("vector-index"))
    (output/'start.cmd').write_text('@echo off\ncd /d "%~dp0"\necho Open http://127.0.0.1:8181 once the application starts\njava -jar zhimian.jar\npause\n',encoding='ascii')
    (output/'使用说明.txt').write_text("使用 JDK 17 或更新版本，Windows 下双击 start.cmd，看到 Started 后浏览器打开 http://127.0.0.1:8181 。点击演示登录。\\n关闭窗口或按 Ctrl+C 停止。数据仅保留至本次进程结束。仅供本机演示，使用本地题库、词法检索和规则评分，未配置云端语音与模型。".replace("\\n","\n"),encoding='utf-8-sig')
    with socket.socket() as s:
        s.bind(('127.0.0.1',0));port=s.getsockname()[1]
    base=f'http://127.0.0.1:{port}'
    client=urllib.request.build_opener(urllib.request.ProxyHandler({}))
    token=''
    def request(path,body=None):
        q=urllib.request.Request(base+path,None if body is None else json.dumps(body).encode(),{'Content-Type':'application/json','Authorization':('Bearer '+token if token else '')})
        with client.open(q,timeout=8) as f:return f.read()
    def api(path,body=None):return json.loads(request('/api/'+path,body))
    child=sp.Popen(['java','-jar','zhimian.jar','--server.port='+str(port)],cwd=output)
    try:
        for i in range(90):
            if child.poll() is not None:raise RuntimeError("demo exited")
            try:
                if b'<div id="app"' in request('/'):break
            except OSError:pass
            time.sleep(.5)
        else:raise RuntimeError("demo startup timeout")
        token=api("auth/demo",{})["token"]
        session=api("interviews/start",dict(roleCode="java-backend",maxQuestions=1))
        sid=session["sessionId"]
        data=dict(answerText="Spring 事务和并发测试",turnIndex=1)
        path='interviews/'+sid
        a=api(path+'/answer',data)
        assert a==api(path+'/answer',data)
        assert api(path+'/finish',{})==api('reports/'+sid)
        assert b'<div id="app"' in request('/report/'+sid)
        print("DEMO PASS: web, login, interview, retry, report and deep link")
    finally:child.terminate();child.wait(timeout=15)
    for f in output.iterdir():
        if f.is_file():shutil.copy2(f,target/f.name)
        else:shutil.copytree(f,target/f.name,dirs_exist_ok=True)
