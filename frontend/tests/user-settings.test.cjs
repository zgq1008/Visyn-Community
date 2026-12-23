// Run: node --test tests/user-settings.test.cjs
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const { File } = require('node:buffer')
const { parse, compileScript } = require('@vue/compiler-sfc')
const ts = require('typescript')
const vue = require('vue')

const source = fs.readFileSync(
  path.resolve(__dirname, '../src/pages/user/UserSettingsPage.vue'),
  'utf8',
)
const compiled = ts.transpileModule(
  compileScript(parse(source).descriptor, { id: 'user-settings-test' }).content,
  { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } },
).outputText
const avatarUrl = 'https://images.example/avatar/new.png'
const success = (data) => ({ data: { code: 0, data } })
const image = (name = 'avatar.png') => new File(['image'], name, { type: 'image/png' })

function createPage(options = {}) {
  const calls = []
  const messages = []
  const revoked = []
  let nextPreview = 0
  const store = vue.reactive({
    loginUser: {
      id: '2096506980875984897',
      userName: '原用户名',
      userAvatar: 'https://images.example/avatar/old.png',
      userProfile: '原简介',
      userRole: 'user',
    },
    setLoginUser(user) {
      store.loginUser = user
    },
  })
  const dependencies = {
    vue: { ...vue, onUnmounted: vue.onScopeDispose },
    'ant-design-vue': {
      message: Object.fromEntries(
        ['error', 'warning', 'success'].map((type) => [
          type,
          (text) => messages.push({ type, text }),
        ]),
      ),
    },
    '@/access/accessEnum': { default: { ADMIN: 'admin' } },
    '@/stores/useLoginUserStore': { useLoginUserStore: () => store },
    '@/service/api/userController': {
      async userControllerUploadAvatar(body, file) {
        calls.push({ type: 'upload', body, file })
        return options.upload ? options.upload(file) : success(avatarUrl)
      },
      async userControllerUpdateMyInfo(body) {
        calls.push({ type: 'update', body })
        return options.update ? options.update(body) : success(true)
      },
      async userControllerGetLoginUser() {
        calls.push({ type: 'refresh' })
        return options.refresh ? options.refresh() : success({ ...store.loginUser })
      },
    },
  }
  const module = { exports: {} }
  vm.runInNewContext(compiled, {
    exports: module.exports,
    require: (name) => {
      assert.ok(name in dependencies, `Unexpected dependency: ${name}`)
      return dependencies[name]
    },
    URL: {
      createObjectURL: () => `blob:avatar-${++nextPreview}`,
      revokeObjectURL: (url) => revoked.push(url),
    },
  })
  const scope = vue.effectScope()
  const state = scope.run(() => module.exports.default.setup({}, { expose() {} }))
  return { state, calls, messages, revoked, store, dispose: () => scope.stop() }
}

test('selecting previews locally; invalid files preserve the valid selection; cancel releases it', () => {
  const page = createPage()
  const file = image()
  assert.equal(page.state.handleSelectAvatar(file), false)
  assert.equal(page.state.displayedAvatar.value, 'blob:avatar-1')
  assert.equal(page.calls.length, 0)
  for (const invalid of [
    new File(['text'], 'note.txt', { type: 'text/plain' }),
    new File([], 'empty.png', { type: 'image/png' }),
    new File([new Uint8Array(2 * 1024 * 1024 + 1)], 'large.png', { type: 'image/png' }),
  ]) {
    assert.equal(page.state.handleSelectAvatar(invalid), false)
    assert.equal(page.state.selectedAvatarFile.value, file)
  }
  page.state.clearAvatarSelection()
  assert.equal(page.state.displayedAvatar.value, page.store.loginUser.userAvatar)
  assert.deepEqual(page.revoked, ['blob:avatar-1'])
  page.dispose()
})

test('saving uploads first, updates only personal fields, and synchronizes the login user', async () => {
  const page = createPage()
  const file = image()
  page.state.handleSelectAvatar(file)
  page.state.formState.userName = ' 新用户名 '
  page.state.formState.userProfile = ' 新简介 '
  await page.state.handleSubmit()
  assert.deepEqual(
    page.calls.map((call) => call.type),
    ['upload', 'update', 'refresh'],
  )
  assert.equal(page.calls[0].file, file)
  assert.deepEqual(JSON.parse(JSON.stringify(page.calls[1].body)), {
    userName: '新用户名',
    userAvatar: avatarUrl,
    userProfile: '新简介',
  })
  assert.equal(page.store.loginUser.userAvatar, avatarUrl)
  assert.equal(page.state.selectedAvatarFile.value, null)
  assert.deepEqual(page.revoked, ['blob:avatar-1'])
  page.dispose()
})

test('failed upload stops profile saving and keeps the preview available for retry', async () => {
  const page = createPage({ upload: () => ({ data: { code: 50000, message: '上传失败' } }) })
  page.state.handleSelectAvatar(image())
  await page.state.handleSubmit()
  assert.deepEqual(
    page.calls.map((call) => call.type),
    ['upload'],
  )
  assert.equal(page.state.displayedAvatar.value, 'blob:avatar-1')
  assert.equal(page.state.submitting.value, false)
  assert.equal(page.state.uploadingAvatar.value, false)
  assert.equal(page.messages[0].type, 'error')
  page.dispose()
})

test('retrying a failed profile save reuses the uploaded URL; choosing another file resets it', async () => {
  let allowSave = false
  const page = createPage({
    update: () => (allowSave ? success(true) : { data: { code: 50000, message: '保存失败' } }),
  })
  page.state.handleSelectAvatar(image())
  await page.state.handleSubmit()
  await page.state.handleSubmit()
  assert.equal(page.calls.filter((call) => call.type === 'upload').length, 1)
  assert.equal(page.store.loginUser.userAvatar, 'https://images.example/avatar/old.png')
  page.state.handleSelectAvatar(image('replacement.png'))
  allowSave = true
  await page.state.handleSubmit()
  assert.equal(page.calls.filter((call) => call.type === 'upload').length, 2)
  assert.deepEqual(page.revoked, ['blob:avatar-1', 'blob:avatar-2'])
  page.dispose()
})

test('refresh failure after saving preserves the new avatar and logged-in state', async () => {
  const page = createPage({
    refresh: () => {
      throw new Error('Network error')
    },
  })
  page.state.handleSelectAvatar(image())
  await page.state.handleSubmit()
  assert.equal(page.store.loginUser.userAvatar, avatarUrl)
  assert.equal(page.store.loginUser.id, '2096506980875984897')
  assert.equal(page.messages.at(-1).type, 'warning')
  page.dispose()
})

test('saving without a new avatar skips uploading and rejects duplicate submits', async () => {
  let finishUpdate
  const page = createPage({
    update: () =>
      new Promise((resolve) => {
        finishUpdate = resolve
      }),
  })
  const pending = page.state.handleSubmit()
  await page.state.handleSubmit()
  assert.deepEqual(
    page.calls.map((call) => call.type),
    ['update'],
  )
  finishUpdate(success(true))
  await pending
  assert.equal(page.calls.filter((call) => call.type === 'update').length, 1)
  page.dispose()
})

test('a same-user refresh does not overwrite drafts; unmounting releases the preview', async () => {
  const page = createPage()
  page.state.formState.userName = '未保存的用户名'
  page.state.handleSelectAvatar(image())
  page.store.setLoginUser({ ...page.store.loginUser })
  await vue.nextTick()
  assert.equal(page.state.formState.userName, '未保存的用户名')
  assert.equal(page.state.displayedAvatar.value, 'blob:avatar-1')
  page.dispose()
  assert.deepEqual(page.revoked, ['blob:avatar-1'])
})
