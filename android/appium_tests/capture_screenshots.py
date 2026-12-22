import os
import subprocess
import time
from appium import webdriver
from appium.options.android import UiAutomator2Options
from appium.webdriver.common.appiumby import AppiumBy
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

SCRATCH = r"C:\Users\kanna\.gemini\antigravity-cli\brain\6d320b3b-5a38-4754-9a61-2ae0a1000b74\scratch"
ADB = os.path.expandvars(r"%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe")
PKG = "com.abezb.thirukuraldaily"

def adb_screencap(filename):
    data = subprocess.check_output([ADB, "-s", "a07262ed", "exec-out", "screencap", "-p"])
    with open(os.path.join(SCRATCH, filename), "wb") as f:
        f.write(data)

# 1. Home screen widget
subprocess.run([ADB, "-s", "a07262ed", "shell", "input", "keyevent", "3"], check=True)
time.sleep(1.2)
adb_screencap("raw_home.png")

# 2. App screens via Appium
options = UiAutomator2Options()
options.platform_name = "Android"
options.automation_name = "UiAutomator2"
options.udid = "a07262ed"
options.app_package = PKG
options.app_activity = f"{PKG}.ui.MainActivity"
options.no_reset = True

drv = webdriver.Remote("http://127.0.0.1:4723", options=options)
drv.terminate_app(PKG)
drv.activate_app(PKG)

def wait_id(res_id):
    return WebDriverWait(drv, 15).until(
        EC.presence_of_element_located((AppiumBy.ID, f"{PKG}:id/{res_id}"))
    )

wait_id("main_preview_image")
time.sleep(1)
drv.get_screenshot_as_file(os.path.join(SCRATCH, "raw_main.png"))

# Open Customize sheet
for _ in range(4):
    els = drv.find_elements(AppiumBy.ID, f"{PKG}:id/btn_customize")
    if els:
        els[0].click()
        break
    s = drv.get_window_size()
    drv.swipe(s["width"] // 2, int(s["height"] * 0.72), s["width"] // 2, int(s["height"] * 0.32), 350)

wait_id("preview_image")
time.sleep(1)
drv.get_screenshot_as_file(os.path.join(SCRATCH, "raw_customize.png"))
drv.back()
time.sleep(0.5)

# Open Browse Kurals
for _ in range(4):
    els = drv.find_elements(AppiumBy.ID, f"{PKG}:id/btn_browse_all")
    if els:
        els[0].click()
        break
    s = drv.get_window_size()
    drv.swipe(s["width"] // 2, int(s["height"] * 0.72), s["width"] // 2, int(s["height"] * 0.32), 350)

wait_id("group_title")
time.sleep(0.8)
drv.get_screenshot_as_file(os.path.join(SCRATCH, "raw_browse.png"))

# Drill into first Paal -> Adhigaram -> open Kural 1 Detail
drv.find_element(AppiumBy.ID, f"{PKG}:id/group_title").click()
wait_id("group_title").click()
wait_id("item_kural_num").click()
wait_id("detail_kural_line1")
time.sleep(0.8)
drv.get_screenshot_as_file(os.path.join(SCRATCH, "raw_detail.png"))

drv.quit()
print("Captured all 5 screenshots!")
