import json
import os
import re
import subprocess
import time
import urllib.error
import urllib.parse
import urllib.request
from http.cookiejar import CookieJar
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
HOST = os.environ.get("E2E_HOST", "localhost")
CAS_LOGIN_URL = f"http://{HOST}:12388/cas/login"
CLIENT_URLS = {
    18080: f"http://{HOST}:18080",
    28080: f"http://{HOST}:28080",
}


def new_browser():
    return urllib.request.build_opener(urllib.request.HTTPCookieProcessor(CookieJar()))


def request(browser, url, data=None, timeout=30):
    try:
        return browser.open(url, data=data, timeout=timeout)
    except urllib.error.HTTPError as error:
        return error


def assert_status(response, expected):
    assert response.code == expected, f"Expected HTTP {expected}, got {response.code} for {response.geturl()}"


def wait_until_ready(url):
    deadline = time.monotonic() + 180
    last_error = None
    while time.monotonic() < deadline:
        try:
            response = request(new_browser(), url, timeout=5)
            if response.code == 200:
                response.read()
                print(f"Ready: {url}")
                return
            last_error = RuntimeError(f"HTTP {response.code}")
        except (OSError, urllib.error.URLError) as error:
            last_error = error
        time.sleep(2)
    raise RuntimeError(f"Service did not become ready: {url}") from last_error


def verify_custom_login_page():
    browser = new_browser()
    response = request(browser, CAS_LOGIN_URL)
    assert_status(response, 200)
    html = response.read().decode()
    assert 'id="poc-brand"' in html, "Custom CAS login branding was not rendered"
    assert "Sign in once and access both demo applications." in html
    assert 'data-poc-theme="solon-cas"' in html
    assert 'href="/cas/css/poc.css"' in html
    css = request(browser, f"http://{HOST}:12388/cas/css/poc.css")
    assert_status(css, 200)
    assert "--poc-primary: #4f46e5" in css.read().decode()
    print("Custom CAS login template and stylesheet: passed")


def submit_login(browser, port, password):
    response = browser.open(f"{CLIENT_URLS[port]}/sf?client_name=casClient", timeout=30)
    html = response.read().decode()
    match = re.search(r'name="execution" value="([^"]+)"', html)
    assert match, f"CAS credential form not found for client {port}"
    form = urllib.parse.urlencode({
        "username": "casuser",
        "password": password,
        "execution": match.group(1),
        "_eventId": "submit",
    }).encode()
    return request(browser, response.geturl(), form)


def verify_database_policy():
    command = [
        "docker", "compose", "exec", "-T", "mysql",
        "mysql", "-ucas", "-pcas-password", "cas", "--batch", "--skip-column-names",
        "-e", "SELECT CONCAT_WS(',', ptype, v0, v1, v2) FROM casbin_rule ORDER BY id",
    ]
    result = subprocess.run(command, cwd=ROOT, text=True, capture_output=True, check=True)
    actual = result.stdout.splitlines()
    expected = [
        "p,admin,/admin,GET",
        "p,viewer,/viewer,GET",
        "g,casuser,admin,",
    ]
    assert actual == expected, f"Unexpected Casbin database policy: {actual}"
    print("MySQL Casbin policy: expected p and g rules found")


def main():
    wait_until_ready(CAS_LOGIN_URL)
    verify_custom_login_page()
    for base_url in CLIENT_URLS.values():
        wait_until_ready(f"{base_url}/login")
    verify_database_policy()

    anonymous = new_browser()
    for path in ("/api/profile", "/admin", "/viewer"):
        assert_status(request(anonymous, CLIENT_URLS[18080] + path), 401)
    assert_status(request(anonymous, CLIENT_URLS[18080] + "/sf?client_name=unknown"), 400)
    assert_status(request(anonymous, CLIENT_URLS[18080] + "/callback"), 400)
    invalid_ticket = request(
        anonymous,
        CLIENT_URLS[18080] + "/callback?ticket=ST-invalid&client_name=casClient",
    )
    assert_status(invalid_ticket, 401)
    assert invalid_ticket.read().decode() == "CAS ticket validation failed"
    print("Anonymous access, unknown client, missing ticket, and invalid ticket: passed")

    wrong_password = submit_login(new_browser(), 18080, "wrong-password")
    assert_status(wrong_password, 401)
    print("Wrong MySQL password: rejected with HTTP 401")

    browser = new_browser()
    first = submit_login(browser, 18080, "Mellon")
    assert_status(first, 200)
    assert first.geturl() == CLIENT_URLS[18080] + "/index", first.geturl()
    first_profile = json.loads(browser.open(CLIENT_URLS[18080] + "/api/profile", timeout=30).read())
    assert first_profile["id"] == "casuser"
    assert_status(request(browser, CLIENT_URLS[18080] + "/admin"), 200)
    assert_status(request(browser, CLIENT_URLS[18080] + "/viewer"), 403)
    print("Client 18080: JDBC login and database-backed RBAC passed")

    second = browser.open(CLIENT_URLS[28080] + "/sf?client_name=casClient", timeout=30)
    second_html = second.read().decode()
    assert second.geturl() == CLIENT_URLS[28080] + "/index", second.geturl()
    assert 'name="execution"' not in second_html, "CAS unexpectedly requested credentials again"
    second_profile = json.loads(browser.open(CLIENT_URLS[28080] + "/api/profile", timeout=30).read())
    assert second_profile["id"] == "casuser"
    assert str(second_profile["attributes"]["isFromNewLogin"]).lower() == "false"
    assert_status(request(browser, CLIENT_URLS[28080] + "/admin"), 200)
    assert_status(request(browser, CLIENT_URLS[28080] + "/viewer"), 403)
    print("Client 28080: SSO without a second credential form and RBAC passed")

    logout = request(browser, CLIENT_URLS[18080] + "/logout", b"")
    assert_status(logout, 200)
    assert logout.geturl() == CLIENT_URLS[18080] + "/login"
    assert_status(request(browser, CLIENT_URLS[18080] + "/api/profile"), 401)
    assert_status(request(browser, CLIENT_URLS[28080] + "/api/profile"), 200)
    print("Logout isolation: client 18080 cleared, client 28080 retained")

    print("All CAS E2E tests passed")


if __name__ == "__main__":
    main()
