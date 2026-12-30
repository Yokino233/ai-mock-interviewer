"""Windows: isolate Redis; run_mysql.py independently manages disposable MySQL."""
import subprocess as sp, shutil, os, socket, tempfile, secrets, sys, time
from pathlib import Path
binary=os.getenv('REDIS_TEST_EXE') or shutil.which('redis-server.exe')
if not binary: raise SystemExit('Set REDIS_TEST_EXE to redis-server.exe')
exe=Path(binary).resolve()
with tempfile.TemporaryDirectory(prefix="traffic-") as wd:
    with socket.socket() as sock:
        sock.bind(('127.0.0.1',0))
        port=sock.getsockname()[1]
    password=secrets.token_hex(18)
    (Path(wd)/'redis.conf').write_text(f'bind 127.0.0.1\nprotected-mode yes\nport {port}\nrequirepass {password}\nsave ""\nappendonly no\n',encoding='ascii')
    db=sp.Popen([str(exe),'redis.conf'],cwd=wd)
    try:
        for i in range(100):
            if db.poll()!=None: raise RuntimeError('Redis failed to start')
            try:
                with socket.create_connection(('127.0.0.1',port),.25) as s:
                    s.sendall(f'AUTH {password}\r\nPING\r\n'.encode())
                    assert b'+OK' in s.recv(64)
                    break
            except OSError: time.sleep(.1)
        else:raise RuntimeError('Redis startup timeout')
        sp.run([sys.executable,'tools/run_mysql.py','--traffic'],check=True,
               env={**os.environ,'TEST_REDIS_URI':f'redis://:{password}@127.0.0.1:{port}/0'})
    finally:
        if db.poll() is None:
            db.terminate()
            db.wait(timeout=10)
