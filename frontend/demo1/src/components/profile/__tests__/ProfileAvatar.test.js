// @vitest-environment jsdom
import { createApp, h, nextTick } from 'vue'
import { createPinia, setActivePinia } from 'pinia'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import ProfileAvatar from '../ProfileAvatar.vue'
import UserAvatar from '@/components/UserAvatar.vue'
import { useStudentStore } from '@/stores/modules/student'

const mocks = vi.hoisted(() => ({
  upload: vi.fn(), success: vi.fn(), warning: vi.fn(), revoke: vi.fn(),
  objectUrl: vi.fn()
}))
vi.mock('@/api/modules/student', () => ({ studentAPI: { uploadAvatar: mocks.upload } }))
vi.mock('element-plus', async (importOriginal) => ({
  ...await importOriginal(),
  ElMessage: { success: mocks.success, warning: mocks.warning }
}))

const oldUrl = '/api/student/avatars/old.png'
const newUrl = '/api/student/avatars/new.png'
let app, host, store
const settle = async () => { await new Promise(resolve => setTimeout(resolve, 0)); await nextTick() }
const button = text => [...host.querySelectorAll('button')].find(item => item.textContent.includes(text))
const select = async (file = new File(['test image'], 'avatar.png', { type: 'image/png' })) => {
  const input = host.querySelector('input[type="file"]')
  Object.defineProperty(input, 'files', { configurable: true, value: [file] })
  input.dispatchEvent(new Event('change', { bubbles: true }))
  await nextTick()
  return file
}
const previewLoaded = async () => {
  host.querySelector('.profile-avatar img').dispatchEvent(new Event('load'))
  await nextTick()
}

beforeEach(async () => {
  vi.clearAllMocks()
  vi.stubEnv('VITE_API_BASE_URL', '')
  localStorage.clear()
  mocks.objectUrl.mockReturnValue('blob:avatar-preview')
  vi.stubGlobal('URL', class extends URL {
    static createObjectURL(file) { return mocks.objectUrl(file) }
    static revokeObjectURL(url) { mocks.revoke(url) }
  })
  const pinia = createPinia()
  setActivePinia(pinia)
  store = useStudentStore()
  store.$patch({ token: 'synthetic-token', userInfo: { id: 'student-a', nickname: '小明', avatarUrl: oldUrl } })
  localStorage.setItem('study_helper_user', JSON.stringify(store.userInfo))
  host = document.createElement('div')
  document.body.appendChild(host)
  app = createApp({
    render: () => h('div', [
      h(UserAvatar, { class: 'nav-avatar', src: store.userInfo?.avatarUrl || '', name: store.getNickname }),
      h(ProfileAvatar)
    ])
  })
  app.use(pinia)
  app.mount(host)
  await nextTick()
})

afterEach(() => {
  app.unmount()
  host.remove()
  localStorage.clear()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
})

describe('profile avatar upload', () => {
  it('previews locally and cancels without changing the saved avatar', async () => {
    await select()
    expect(button('保存头像').disabled).toBe(true)
    expect(host.querySelector('.profile-avatar img').src).toContain('blob:avatar-preview')
    expect(host.querySelector('.nav-avatar img').getAttribute('src')).toBe(oldUrl)
    expect(mocks.upload).not.toHaveBeenCalled()
    button('取消').click()
    await nextTick()
    expect(host.querySelector('.profile-avatar img').getAttribute('src')).toBe(oldUrl)
    expect(mocks.revoke).toHaveBeenCalledWith('blob:avatar-preview')
    expect(store.userInfo.avatarUrl).toBe(oldUrl)
  })

  it('saves once, updates navigation, and persists the avatar for refresh', async () => {
    let resolveUpload
    mocks.upload.mockReturnValue(new Promise(resolve => { resolveUpload = resolve }))
    const file = await select()
    await previewLoaded()
    button('保存头像').click()
    button('保存头像').click()
    await nextTick()
    expect(mocks.upload).toHaveBeenCalledExactlyOnceWith(file)
    expect(host.querySelector('input').disabled).toBe(true)
    expect(store.userInfo.avatarUrl).toBe(oldUrl)
    resolveUpload({ avatarUrl: newUrl })
    await settle()
    expect(host.querySelector('.profile-avatar img').getAttribute('src')).toBe(newUrl)
    expect(host.querySelector('.nav-avatar img').getAttribute('src')).toBe(newUrl)
    expect(JSON.parse(localStorage.getItem('study_helper_user')).avatarUrl).toBe(newUrl)
    expect(useStudentStore(createPinia()).userInfo.avatarUrl).toBe(newUrl)
    expect(mocks.success).toHaveBeenCalledWith('头像已更新')
    expect(mocks.revoke).toHaveBeenCalledWith('blob:avatar-preview')
  })

  it('keeps the original avatar and preview after failure, then supports retry', async () => {
    mocks.upload.mockRejectedValueOnce(new Error('保存失败')).mockResolvedValueOnce({ avatarUrl: newUrl })
    await select()
    await previewLoaded()
    button('保存头像').click()
    await settle()
    expect(host.querySelector('[role="alert"]').textContent).toContain('可重试保存')
    expect(store.userInfo.avatarUrl).toBe(oldUrl)
    expect(JSON.parse(localStorage.getItem('study_helper_user')).avatarUrl).toBe(oldUrl)
    expect(mocks.success).not.toHaveBeenCalled()
    expect(host.querySelector('.profile-avatar img').src).toContain('blob:avatar-preview')
    button('保存头像').click()
    await settle()
    expect(store.userInfo.avatarUrl).toBe(newUrl)
    expect(host.querySelector('[role="alert"]')).toBeNull()
  })

  it('rejects invalid types, oversize files, and images that cannot be previewed', async () => {
    await select(new File(['<svg/>'], 'bad.svg', { type: 'image/svg+xml' }))
    await select(new File([new Uint8Array(5 * 1024 * 1024 + 1)], 'large.png', { type: 'image/png' }))
    expect(mocks.objectUrl).not.toHaveBeenCalled()
    await select()
    host.querySelector('.profile-avatar img').dispatchEvent(new Event('error'))
    await nextTick()
    expect(button('保存头像')).toBeUndefined()
    expect(mocks.warning).toHaveBeenCalledTimes(3)
    expect(mocks.upload).not.toHaveBeenCalled()
  })

  it('falls back to the nickname for a broken image and tries a changed URL', async () => {
    host.querySelector('.nav-avatar img').dispatchEvent(new Event('error'))
    await nextTick()
    expect(host.querySelector('.nav-avatar').textContent).toBe('小')
    store.userInfo.avatarUrl = newUrl
    await nextTick()
    expect(host.querySelector('.nav-avatar img').getAttribute('src')).toBe(newUrl)
  })

  it('loads saved images from the configured API server', async () => {
    vi.stubEnv('VITE_API_BASE_URL', 'https://api.example.test/')
    store.userInfo.avatarUrl = newUrl
    await nextTick()
    expect(host.querySelector('.nav-avatar img').getAttribute('src')).toBe(`https://api.example.test${newUrl}`)
  })

  it('does not apply an upload response to an account switched while saving', async () => {
    let resolveUpload
    mocks.upload.mockReturnValue(new Promise(resolve => { resolveUpload = resolve }))
    await select()
    await previewLoaded()
    button('保存头像').click()
    store.$patch({ token: 'another-token', userInfo: { id: 'student-b', nickname: '另一个学员', avatarUrl: oldUrl } })
    resolveUpload({ avatarUrl: newUrl })
    await settle()
    expect(store.userInfo.avatarUrl).toBe(oldUrl)
    expect(mocks.success).not.toHaveBeenCalled()
    expect(host.querySelector('[role="alert"]').textContent).toContain('登录状态已变化')
  })
})
