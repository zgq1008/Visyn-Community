// Run: node --test tests/picture-edit-session.test.cjs
// Executes the actual Vue setup code with an in-memory WebSocket server.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const { parse, compileScript } = require('@vue/compiler-sfc')
const ts = require('typescript')
const vue = require('vue')

const root = path.resolve(__dirname, '..')
const source = fs.readFileSync(path.join(root, 'src/components/ImageCropper.vue'), 'utf8')
const compiled = ts.transpileModule(
  compileScript(parse(source).descriptor, { id: 'session-test' }).content,
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } },
).outputText
const constants = {
  PICTURE_EDIT_MESSAGE_TYPE_ENUM: Object.fromEntries(
    ['INFO', 'ERROR', 'ENTER_EDIT', 'EXIT_EDIT', 'EDIT_ACTION', 'EDIT_STATE'].map((key) => [
      key,
      key,
    ]),
  ),
  PICTURE_EDIT_ACTION_ENUM: Object.fromEntries(
    ['ROTATE_LEFT', 'ROTATE_RIGHT', 'ZOOM_IN', 'ZOOM_OUT'].map((key) => [key, key]),
  ),
}

function createRoom() {
  const clients = []
  const pending = []
  let owner
  function broadcast(type, user, extra = {}) {
    for (const client of clients.filter((item) => item.connected)) {
      client.emit(type, { type, user, ...extra })
    }
  }
  function client(user) {
    let socket
    const scope = vue.effectScope()
    class FakeSocket {
      handlers = new Map()
      connected = false
      sent = []
      constructor() {
        socket = this
        clients.push(this)
        this.user = user
      }
      on(type, handler) {
        this.handlers.set(type, handler)
      }
      emit(type, data) {
        this.handlers.get(type)?.(data)
      }
      connect() {
        this.connected = true
        this.emit('open')
        broadcast('INFO', user, { message: '用户加入编辑' })
        this.emit('EDIT_STATE', { user: owner })
      }
      disconnect() {
        this.connected = false
        this.emit('close')
      }
      sendMessage(message) {
        if (!this.connected) return false
        this.sent.push(message)
        pending.push(() => {
          if (message.type === 'ENTER_EDIT') {
            if (owner) {
              this.emit('ERROR', { message: '已有用户编辑' })
              return
            }
            owner = user
            broadcast('ENTER_EDIT', owner)
          } else if (message.type === 'EXIT_EDIT') {
            if (owner?.id !== user.id) {
              this.emit('ERROR', { message: '无权退出' })
              return
            }
            owner = undefined
            broadcast('EXIT_EDIT', user)
            broadcast('INFO', user, { message: '用户退出编辑' })
          } else {
            broadcast('EDIT_ACTION', user, { editAction: message.editAction })
          }
        })
        return true
      }
    }
    const module = { exports: {} }
    const dependencies = {
      vue: { ...vue, onUnmounted: vue.onScopeDispose },
      'ant-design-vue': { message: { info() {}, error() {}, warning() {}, success() {} } },
      '@/service/pictureUpload.ts': {
        uploadPictureFile: () => {
          throw Error('Unexpected upload')
        },
      },
      '@/stores/useLoginUserStore.ts': { useLoginUserStore: () => ({ loginUser: user }) },
      '@/utils/pictureEditWebSocket.ts': { default: FakeSocket },
      '@/constants/picture.ts': constants,
      '@/constants/space.ts': { SPACE_TYPE_ENUM: { TEAM: 1 } },
    }
    vm.runInNewContext(compiled, {
      exports: module.exports,
      require: (name) => {
        assert.ok(name in dependencies, name)
        return dependencies[name]
      },
      console,
    })
    const state = scope.run(() =>
      module.exports.default.setup(
        { space: { spaceType: 1 }, picture: { id: '2096506980875984897' } },
        { expose() {} },
      ),
    )
    return {
      state,
      scope,
      get socket() {
        return socket
      },
    }
  }
  return {
    client,
    broadcast,
    flush() {
      while (pending.length) pending.shift()()
    },
  }
}

test('opening the modal sends no enter request; INFO.user never grants a lock', async () => {
  const room = createRoom()
  const a = room.client({ id: '2096506980875984897', userName: 'A' })
  a.state.openModal()
  await vue.nextTick()
  assert.equal(a.socket.sent.length, 0)
  assert.equal(a.state.canEnterEdit.value, true)
  assert.equal(a.state.canExitEdit.value, false)
  assert.equal(a.state.canEdit.value, false)
  room.broadcast('INFO', { id: 'other', userName: 'B' })
  assert.equal(a.state.editingUser.value, undefined)
  a.scope.stop()
})

test('logged-out users do not start a collaboration socket', async () => {
  const room = createRoom()
  const guest = room.client({ userName: '未登录', userRole: 'notLogin' })
  guest.state.openModal()
  await vue.nextTick()
  assert.equal(guest.socket, undefined)
  assert.equal(guest.state.canEdit.value, false)
  guest.scope.stop()
})

test('two users: acquire, deny takeover, release, and enter without refreshing', async () => {
  const room = createRoom()
  const a = room.client({ id: '2096506980875984897', userName: 'A' })
  const b = room.client({ id: '2096506980875984898', userName: 'B' })
  a.state.openModal()
  b.state.openModal()
  await vue.nextTick()
  a.state.enterEdit()
  a.state.enterEdit()
  assert.equal(a.socket.sent.length, 1)
  assert.equal(a.state.canEdit.value, false, 'wait for server acknowledgement')
  room.flush()
  assert.equal(a.state.canEdit.value, true)
  assert.equal(b.state.canEnterEdit.value, false)
  b.state.enterEdit()
  b.state.exitEdit()
  b.state.rotateLeft()
  assert.equal(b.socket.sent.length, 0)
  room.broadcast('INFO', { id: '2096506980875984898', userName: 'B' })
  assert.equal(a.state.editingUser.value.userName, 'A')
  a.state.exitEdit()
  assert.equal(a.state.canEdit.value, false)
  assert.equal(b.state.canEnterEdit.value, false, 'wait for release acknowledgement')
  room.flush()
  assert.equal(a.state.canEnterEdit.value, true)
  assert.equal(b.state.canEnterEdit.value, true)
  assert.equal(a.state.canExitEdit.value, false)
  b.state.enterEdit()
  room.flush()
  assert.equal(b.state.canEdit.value, true)
  assert.equal(a.state.canEnterEdit.value, false)
  a.scope.stop()
  b.scope.stop()
})

test('a new connection preserves the existing editor; stale socket messages are ignored', async () => {
  const room = createRoom()
  const a = room.client({ id: '1', userName: 'A' })
  a.state.openModal()
  await vue.nextTick()
  a.state.enterEdit()
  room.flush()
  const b = room.client({ id: '2', userName: 'B' })
  b.state.openModal()
  await vue.nextTick()
  assert.equal(a.state.editingUser.value.userName, 'A')
  assert.equal(b.state.canEnterEdit.value, false)
  const oldSocket = b.socket
  b.state.closeModal()
  await vue.nextTick()
  oldSocket.emit('ENTER_EDIT', { user: { id: '2' } })
  assert.equal(b.state.editingUser.value, undefined)
  a.scope.stop()
  b.scope.stop()
})

test('remote actions are not rebroadcast, self echoes do not rotate twice', async () => {
  const room = createRoom()
  const a = room.client({ id: '1' })
  const b = room.client({ id: '2' })
  let rotationsA = 0,
    rotationsB = 0
  a.state.cropperRef.value = {
    rotateLeft() {
      rotationsA++
    },
  }
  b.state.cropperRef.value = {
    rotateLeft() {
      rotationsB++
    },
  }
  a.state.openModal()
  b.state.openModal()
  await vue.nextTick()
  a.state.enterEdit()
  room.flush()
  a.state.rotateLeft()
  room.flush()
  assert.equal(rotationsA, 1)
  assert.equal(rotationsB, 1)
  assert.equal(b.socket.sent.length, 0)
  a.scope.stop()
  b.scope.stop()
})
