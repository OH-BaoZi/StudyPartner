import request from '../request'

export const kgAPI = {
  // 获取所有知识点
  getAll: () => request.get('/api/knowledge-graph/all'),

  // 按类型查询
  getByType: (type) => request.get(`/api/knowledge-graph/type/${type}`),

  // 获取图谱可视化数据（传 studentId 时附带掌握度）
  getVisualization: (studentId) =>
    request.get('/api/knowledge-graph/visualize', {
      params: studentId ? { studentId } : {}
    }),

  // 获取学生掌握度列表
  getMastery: (studentId) => request.get(`/api/knowledge-graph/mastery/${studentId}`),

  // 获取知识树
  getTree: () => request.get('/api/knowledge-graph/tree'),

  // 根据薄弱项推荐学习路径
  recommend: (data) => request.post('/api/knowledge-graph/recommend', data),

  // 获取学习路径
  getPath: (from, to) => request.get('/api/knowledge-graph/path', { params: { from, to } }),

  // 统计信息
  getStats: () => request.get('/api/knowledge-graph/stats')
}
