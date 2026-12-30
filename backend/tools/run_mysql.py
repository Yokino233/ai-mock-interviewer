"""Run the HTTP concurrency test against a disposable MySQL 8 instance on Windows."""
from pathlib import Path
import shutil,os,tempfile,subprocess as sp,secrets,sys,socket,time
BASE=Path(__file__).resolve().parent
if not os.getenv('MYSQL_HOME_LAB'): raise SystemExit('Set MYSQL_HOME_LAB to the MySQL installation directory')
DB=Path(os.environ['MYSQL_HOME_LAB']).resolve()
mvn=os.getenv('MVN_LAB') or shutil.which('mvn.cmd') or shutil.which('mvn')
agent=Path.home()/'.m2/repository/net/bytebuddy/byte-buddy-agent/1.14.19/byte-buddy-agent-1.14.19.jar'
def run(args,**kw):
    return sp.run(list(map(str,args)),check=True,timeout=kw.pop('timeout',120),**kw)
if __name__=='__main__':
    if not mvn: raise SystemExit('Set MVN_LAB to mvn.cmd')
    if not Path('pom.xml').exists(): raise SystemExit('Run from backend/')
    with tempfile.TemporaryDirectory(prefix='interview-lab-') as name:
        work=Path(name)
        (work/'db').mkdir()
        flags=[DB/'bin/mysqld.exe','--no-defaults','--basedir='+str(DB),'--datadir='+str(work/'db'),'--console','--innodb-buffer-pool-size=128M','--skip-log-bin','--mysqlx=OFF','--secure-file-priv=NULL']
        run(flags+['--initialize-insecure','--skip-networking'],cwd=work)
        with socket.socket() as sock:
            sock.bind(('127.0.0.1',0)); port=sock.getsockname()[1]
        password=secrets.token_hex(24)
        init=work/'bootstrap.sql'
        init.write_text("ALTER USER 'root'@'localhost' IDENTIFIED BY '"+password+"';\nCREATE DATABASE interview_lab DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;\nCREATE USER 'lab'@'127.0.0.1' IDENTIFIED BY '"+password+"';\nGRANT ALL ON interview_lab.* TO 'lab'@'127.0.0.1';\n",encoding='ascii')
        proc=sp.Popen(list(map(str,flags+['--init-file='+str(init),'--bind-address=127.0.0.1','--port='+str(port),'--max-connections=80'])),cwd=work)
        try:
            for _ in range(240):
                if proc.poll()!=None:raise RuntimeError('private server failed to start')
                try:
                    with socket.create_connection(('127.0.0.1',port),.25):break
                except OSError:time.sleep(.15)
            else:raise RuntimeError('startup timeout')
            env={**os.environ,'INTERVIEW_TEST_MYSQL_PORT':str(port),'INTERVIEW_TEST_MYSQL_PASSWORD':password,'DASHSCOPE_API_KEY':''}
            command=[mvn,'-o','-q','-Dtest=InterviewConcurrencyTest','-Dprobe.workers=32','-Dprobe.rounds=3']
            if '--traffic' in sys.argv:
                command[3]='-Dtest=InterviewConcurrencyTest#traffic'
                command.append('-Dprobe.traffic=true')
            if '--live' in sys.argv:
                command.append('-Dprobe.live=true')
                env['DASHSCOPE_API_KEY']=os.environ['DASHSCOPE_API_KEY']
            if agent.is_file(): command.append('-DargLine=-javaagent:'+str(agent))
            run(command+['test'],cwd=Path.cwd(),env=env,timeout=210)
        finally:
            if proc.poll()==None:
                try:
                    run([DB/'bin/mysqladmin.exe','--no-defaults','--host=127.0.0.1','--port='+str(port),'--protocol=tcp','--user=root','shutdown'],cwd=work,env={**os.environ,'MYSQL_PWD':password},timeout=20)
                    proc.wait(timeout=20)
                except Exception:
                    if proc.poll()==None: proc.terminate();proc.wait(timeout=10)
            print('Private test server stopped.',flush=True)
