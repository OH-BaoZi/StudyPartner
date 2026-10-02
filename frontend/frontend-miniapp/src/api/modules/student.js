/**
 * 学生 / 登录相关接口
 * 迁移自 demo1/src/api/modules/student.js
 */
import { get, post, put } from '../request'

export const studentAPI = {
  /** 账号密码登录（开发期先用它跑通链路；正式走 wxLogin） */
  login: (data) => post('/api/student/login', data),

  /** 注册 */
  register: (data) => post('/api/student/register', data),

  /**
   * 微信一键登录
   * 后端需新增：收 code → jscode2session 换 openid → 查/建用户 → 返回 JWT + isNewUser
   * TODO(9/23): 后端实现后启用
   */
  wxLogin: (data) => post('/api/student/wx-login', data),

  getById: (id) => get(`/api/student/${id}`),

  update: (id, data) => put(`/api/student/${id}`, data)
}

export default studentAPI
