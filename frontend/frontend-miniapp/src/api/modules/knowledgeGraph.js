/**
 * 知识图谱 / 掌握度接口
 * 对应 KnowledgeGraphController
 */
import { get } from '../request'

export const knowledgeGraphAPI = {
  /** 【创新点·视觉】图谱可视化数据 */
  visualize: (params) => get('/api/knowledge-graph/visualize', params),

  /** 【创新点·视觉】学生知识点掌握度（薄弱红 / 已掌握绿） */
  mastery: (studentId) => get(`/api/knowledge-graph/mastery/${studentId}`),

  /** 树形结构（小程序端更适合画树，替代力导向图） */
  tree: () => get('/api/knowledge-graph/tree'),

  /** 学习路径推荐 */
  recommend: (data) => get('/api/knowledge-graph/recommend', data),

  /** 两点间学习路径 */
  path: (params) => get('/api/knowledge-graph/path', params),

  stats: () => get('/api/knowledge-graph/stats')
}

export default knowledgeGraphAPI
