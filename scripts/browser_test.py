"""Optional system test. Uses a private temporary H2 database, local port 18081 and a separate browser."""
from pathlib import Path
import os
import secrets
import subprocess
import tempfile
import time
from urllib.request import urlopen
from datetime import datetime, timezone, timedelta
from playwright.sync_api import sync_playwright, expect

JAR = Path(__file__).resolve().parents[1] / "AeroNexus.jar"
ROOT = "http://127.0.0.1:18081"
OPS_PASSWORD = secrets.token_hex(12)


def exercise(browser):
    page = browser.new_page(viewport={"width": 1360, "height": 950})
    page.set_default_timeout(15000)
    page.on("dialog", lambda d: d.accept())

    def click(text):
        page.get_by_role("button", name=text, exact=True).first.click()

    def credentials(email, password):
        page.fill("[name=email]", email)
        page.fill("[name=password]", password)
        page.locator(".modal .primary").click()

    page.goto(ROOT)
    page.wait_for_selector(".flight")
    page.set_viewport_size({"width": 390, "height": 844})
    assert page.evaluate("document.documentElement.scrollWidth <= innerWidth")
    page.set_viewport_size({"width": 1360, "height": 950})
    click("Round trip")
    page.locator(".finder .primary").click()
    click("Select")
    click("Select")
    click("Create an account")
    page.fill("[name=name]", "Demo Passenger")
    credentials("traveller@example.test", secrets.token_hex(12))
    page.wait_for_selector(".cabin")
    click("3A")
    click("Return seats")
    click("2F")
    click("Apply FLY10 · Save 10%")
    click("Hold seats")
    click("Simulate decline")
    expect(page.locator(".success")).to_contain_text("declined")
    page.locator("aside .primary").click()
    click("Check in")
    page.wait_for_selector("img")
    page.wait_for_function("document.querySelector('img')?.naturalWidth > 0")
    page.reload()
    click("My trips")
    page.locator(".journey").first.click()
    click("Cancel booking")
    expect(page.locator("aside")).to_contain_text("REFUND")
    print("PASS  round trip, discount, decline and retry, check-in, QR, history, refund")
    click("Sign out")
    click("Sign in")
    credentials("ops@aeronexus.test", OPS_PASSWORD)
    click("Operations")
    click("Delay 30 min")
    expect(page.locator(".ops").first).to_contain_text("DELAYED")
    page.locator("summary").click()
    page.fill("[name=number]", "AN1234")
    page.fill("[name=time]", "15:45")
    page.fill("[name=gate]", "C5")
    page.locator(".schedule button").click()
    expect(page.locator(".ops").filter(has_text="AN1234")).to_have_count(1)
    page.locator(".ops").filter(has_text="AN1234").locator(".danger").click()
    expect(page.locator(".ops").filter(has_text="AN1234")).to_have_count(0)
    print("PASS  delay, create and cancel a scheduled flight")
    click("Book flights")
    click("One way")
    page.locator(".finder select").last.select_option("2")
    page.locator(".finder .primary").click()
    click("Select")
    page.locator(".person input").last.fill("Second Person")
    page.locator(".person select").last.select_option("5")
    page.locator(".pills button").first.click()
    click("3A")
    click("3B")
    click("Hold seats")
    expect(page.locator(".pass")).to_have_count(2)
    page.locator("aside .primary").click()
    expect(page.locator("aside")).to_contain_text("CONFIRMED")
    print("PASS  released seat reused, two travellers and additional baggage")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as folder:
        env = {k:v for k,v in os.environ.items() if not k.startswith(("DB_", "SPRING_"))}
        env.update(PORT="18081", BIND_ADDRESS="127.0.0.1", AERO_ADMIN_PASSWORD=OPS_PASSWORD)
        process = subprocess.Popen(["java", "-Xmx384m", "-jar", str(JAR)], cwd=folder, env=env)
        try:
            for _ in range(120):
                if process.poll() is not None:
                    raise RuntimeError("Could not start test server")
                try:
                    day = (datetime.now(timezone(timedelta(hours=5, minutes=30))) + timedelta(days=1)).date()
                    with urlopen(ROOT + f"/api/v1/flights?from=DEL&to=BOM&date={day}", timeout=4) as r:
                        if r.status == 200 and b"AN" in r.read():
                            break
                    time.sleep(1)
                except OSError:
                    time.sleep(1)
            else:
                raise TimeoutError("Application did not start")
            with sync_playwright() as pw:
                browser = pw.chromium.launch(executable_path=os.getenv("CHROME_BIN"))
                exercise(browser)
                browser.close()
        finally:
            process.terminate()
            process.wait(timeout=45)
