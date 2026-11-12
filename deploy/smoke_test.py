"""Verify a running Docker deployment without calling paid model APIs.

Creates one temporary synthetic account, checks static assets, SPA routing,
authentication and database-backed reads, then deletes only that account.
Requires Python 3.10+ and the standard library.
"""

import argparse
import json
import re
import secrets
from urllib.error import HTTPError
from urllib.request import Request, urlopen


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--base-url', default='http://127.0.0.1:8088')
    args = parser.parse_args()
    base = args.base_url.rstrip('/')
    checks = 0

    def request(path, *, method='GET', data=None, token=None):
        headers = {}
        if token:
            headers['Authorization'] = f'Bearer {token}'
        payload = None
        if data is not None:
            headers['Content-Type'] = 'application/json'
            payload = json.dumps(data).encode('utf-8')
        req = Request(base + path, data=payload, headers=headers, method=method)
        try:
            response = urlopen(req, timeout=30)
        except HTTPError as error:
            response = error
        with response:
            return response.status, response.headers, response.read()

    def api(path, **kwargs):
        status, _, body = request(path, **kwargs)
        result = json.loads(body)
        if status != 200 or result.get('code') != 200:
            raise RuntimeError(f'{path}: HTTP {status}, code {result.get("code")}, {result.get("message")}')
        return result.get('data')

    def passed(label):
        nonlocal checks
        checks += 1
        print(f'PASS {label}')

    for path in ['/', '/auth/login', '/learning/report']:
        status, headers, body = request(path)
        html = body.decode('utf-8')
        assert status == 200 and 'text/html' in headers.get('Content-Type', ''), path
        assert re.search(r'<div\s+id=[\'"]app[\'"]', html), path
        passed(f'SPA {path}')

    assets = set(re.findall(r'(?:src|href)="(/assets/[^\"]+\.(?:js|css))"', html))
    assert assets, 'Built assets are missing from index.html'
    for path in sorted(assets):
        status, headers, body = request(path)
        assert status == 200 and body and 'text/html' not in headers.get('Content-Type', ''), path
    passed(f'{len(assets)} built JS/CSS assets')

    status, _, _ = request('/api/learning/records/unauthenticated')
    assert status == 401, f'API authentication must return HTTP 401, got {status}'
    status, _, _ = request('/api/chat/send/stream', method='POST', data={'content': 'smoke'})
    assert status == 401, f'SSE authentication must return HTTP 401, got {status}'
    passed('REST and SSE authentication')

    username = 'docker_smoke_' + secrets.token_hex(8)
    password = secrets.token_urlsafe(24)
    student = api('/api/student/register', method='POST', data={
        'username': username, 'password': password, 'nickname': 'Docker smoke test',
    })
    student_id = student['id']
    token = None
    try:
        login = api('/api/student/login', method='POST', data={
            'username': username, 'password': password,
        })
        token = login['token']
        assert login['id'] == student_id and login['role'] == 'STUDENT'
        passed('registration and login against MySQL')
        profile = api(f'/api/student/{student_id}', token=token)
        assert profile['username'] == username and not profile.get('password')
        passed('authenticated account read')

        paths = [
            f'/api/learning/records/{student_id}',
            f'/api/learning/stats/{student_id}',
            f'/api/plan/history/{student_id}',
            f'/api/diagonsis/history/{student_id}',
            f'/api/chat/sessions/{student_id}',
            '/api/wrong-questions',
            '/api/wrong-questions/due-summary',
            '/api/knowledge-graph/all',
            f'/api/knowledge-graph/mastery/{student_id}',
            '/api/learning/vocabulary/random',
            '/api/learning/vocabulary/review-queue',
            '/api/learning/listening/materials',
            f'/api/incentive/records/{student_id}',
            f'/api/incentive/group/my/{student_id}',
            '/api/incentive/group/leaderboard',
        ]
        for path in paths:
            api(path, token=token)
            passed(path)
    finally:
        if token:
            api(f'/api/student/{student_id}', method='DELETE', token=token)
            passed('temporary account removed')
        else:
            print(f'Login failed; temporary account {username} may require manual cleanup.')

    print(f'{checks} checks passed; no model API was called.')


if __name__ == '__main__':
    main()
