import request from '../request'

export const incentiveAPI = {
  // 积分与火花
  getPoints: (studentId) => request.get(`/api/incentive/points/${studentId}`),
  getRecords: (studentId, limit = 20) =>
    request.get(`/api/incentive/records/${studentId}`, { params: { limit } }),
  dailyCheckin: (studentId) => request.post(`/api/incentive/checkin/${studentId}`),

  // 学习小组
  createGroup: (data) => request.post('/api/incentive/group/create', data),
  joinGroup: (data) => request.post('/api/incentive/group/join', data),
  leaveGroup: (data) => request.post('/api/incentive/group/leave', data),
  getMyGroups: (studentId) => request.get(`/api/incentive/group/my/${studentId}`),
  getGroupDetail: (groupId, studentId) =>
    request.get(`/api/incentive/group/${groupId}/detail`, { params: { studentId } }),
  getGroupMembers: (groupId) => request.get(`/api/incentive/group/${groupId}/members`),
  getLeaderboard: (limit = 10) =>
    request.get('/api/incentive/group/leaderboard', { params: { limit } })
}
