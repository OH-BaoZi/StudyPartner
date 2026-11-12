import request from '../request'

// 统一导出名为 studentAPI
export const studentAPI = {
  // 登录
  login: (data) => request.post('/api/student/login', data, { skipErrorMessage: true }),

  // 注册
  register: (data) => request.post('/api/student/register', data),

  // 获取学生信息
  getById: (id) => request.get(`/api/student/${id}`),

  // 获取所有学生
  getAll: () => request.get('/api/student/list'),

  // 更新学生信息
  update: (id, data) => request.put(`/api/student/${id}`, data),

  // 上传并保存当前登录学生的头像
  uploadAvatar: (file) => {
    const data = new FormData()
    data.append('file', file)
    return request.post('/api/student/avatar', data)
  },

  // 修改密码
  changePassword: (id, data) => request.put(`/api/student/${id}/password`, data),

  // 删除学生
  delete: (id) => request.delete(`/api/student/${id}`),

  // 检查用户名是否存在
  checkUsername: (username) => request.get('/api/student/check/username', { params: { username } }),

  // 检查手机号是否存在
  checkPhone: (phone) => request.get('/api/student/check/phone', { params: { phone } }),

  // 检查邮箱是否存在
  checkEmail: (email) => request.get('/api/student/check/email', { params: { email } })
}
