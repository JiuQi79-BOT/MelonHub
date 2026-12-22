import http from 'k6/http'
import { check } from 'k6'

export const options = {
  vus: 3,
  duration: '15s',
  thresholds: { http_req_failed: ['rate==0'], checks: ['rate==1'] }
}
export default function () {
  const res = http.get(__ENV.BASE + '/auth/me', { headers: { Authorization: __ENV.BEARER } })
  check(res, { 'authorized profile': r => r.status === 200 && !!r.json('subject') })
}
