const { app, BrowserWindow, session, shell } = require('electron')
const http = require('http')
const fs = require('fs')
const path = require('path')

let staticServer = null
let mainWindow = null

const MIME_TYPES = {
  '.html': 'text/html; charset=utf-8',
  '.js': 'application/javascript; charset=utf-8',
  '.css': 'text/css; charset=utf-8',
  '.json': 'application/json; charset=utf-8',
  '.svg': 'image/svg+xml',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.ico': 'image/x-icon',
  '.woff': 'font/woff',
  '.woff2': 'font/woff2',
  '.ttf': 'font/ttf'
}

function resolveDistDir() {
  if (app.isPackaged) {
    return path.join(process.resourcesPath, 'web-dist')
  }
  return path.resolve(__dirname, '../frontend/dist')
}

function startLocalStaticServer(distDir) {
  return new Promise((resolve, reject) => {
    const server = http.createServer((req, res) => {
      const urlPath = (req.url || '/').split('?')[0]
      let filePath = path.join(distDir, urlPath === '/' ? 'index.html' : urlPath)

      if (!fs.existsSync(filePath) || fs.statSync(filePath).isDirectory()) {
        filePath = path.join(distDir, 'index.html')
      }

      const ext = path.extname(filePath).toLowerCase()
      const contentType = MIME_TYPES[ext] || 'application/octet-stream'

      fs.readFile(filePath, (err, content) => {
        if (err) {
          res.writeHead(500, { 'Content-Type': 'text/plain; charset=utf-8' })
          res.end('Internal Error: ' + err.message)
          return
        }
        res.writeHead(200, { 'Content-Type': contentType })
        res.end(content)
      })
    })

    server.on('error', reject)
    server.listen(0, '127.0.0.1', () => {
      const addr = server.address()
      resolve({ server, port: addr.port })
    })
  })
}

async function createWindow() {
  const distDir = resolveDistDir()
  const { server, port } = await startLocalStaticServer(distDir)
  staticServer = server

  // 自动放行麦克风与音频权限，确保桌面端实时语音零阻碍
  session.defaultSession.setPermissionRequestHandler((_webContents, permission, callback) => {
    if (permission === 'media' || permission === 'audioCapture' || permission === 'microphone') {
      callback(true)
    } else {
      callback(false)
    }
  })

  mainWindow = new BrowserWindow({
    width: 1320,
    height: 840,
    minWidth: 1024,
    minHeight: 700,
    title: '智面 · AI 模拟面试',
    icon: path.join(__dirname, 'icon.png'),
    backgroundColor: '#F8F6F0',
    autoHideMenuBar: true,
    webPreferences: {
      contextIsolation: true,
      nodeIntegration: false
    }
  })

  mainWindow.webContents.setWindowOpenHandler(({ url }) => {
    shell.openExternal(url)
    return { action: 'deny' }
  })

  await mainWindow.loadURL(`http://127.0.0.1:${port}/`)
}

app.whenReady().then(createWindow)

app.on('window-all-closed', () => {
  if (staticServer) {
    try {
      staticServer.close()
    } catch {
      // ignore
    }
    staticServer = null
  }
  if (process.platform !== 'darwin') {
    app.quit()
  }
})
