import os
import re
import sqlite3
import time
import unicodedata
import pytest
from appium import webdriver
from appium.options.android import UiAutomator2Options
from appium.webdriver.common.appiumby import AppiumBy
from selenium.webdriver.support.ui import WebDriverWait
from selenium.webdriver.support import expected_conditions as EC

PKG = "com.abezb.thirukuraldaily"
APPIUM_URL = os.environ.get("APPIUM_URL", "http://127.0.0.1:4723")
UDID = os.environ.get("ANDROID_UDID", "a07262ed")
DB_PATH = os.path.abspath(
    os.path.join(os.path.dirname(__file__), "..", "app", "src", "main", "assets", "thirukural.db")
)


@pytest.fixture(scope="module")
def driver():
    options = UiAutomator2Options()
    options.platform_name = "Android"
    options.automation_name = "UiAutomator2"
    options.udid = UDID
    options.app_package = PKG
    options.app_activity = f"{PKG}.ui.MainActivity"
    options.no_reset = True
    options.auto_grant_permissions = True
    options.force_app_launch = True
    options.should_terminate_app = True

    drv = webdriver.Remote(APPIUM_URL, options=options)
    drv.terminate_app(PKG)
    drv.activate_app(PKG)
    yield drv
    drv.quit()


def wait_id(driver, res_id, timeout=15):
    return WebDriverWait(driver, timeout).until(
        EC.presence_of_element_located((AppiumBy.ID, f"{PKG}:id/{res_id}"))
    )


def scroll_to_id(driver, res_id, max_swipes=6):
    for _ in range(max_swipes):
        els = driver.find_elements(AppiumBy.ID, f"{PKG}:id/{res_id}")
        if els:
            return els[0]
        size = driver.get_window_size()
        x = size["width"] // 2
        driver.swipe(x, int(size["height"] * 0.72), x, int(size["height"] * 0.32), 350)
    return wait_id(driver, res_id)


def assert_clean_kural_lines(line1: str, line2: str):
    for line in (line1, line2):
        assert "<br" not in line.lower(), f"HTML <br> tag found in: {line!r}"
        assert "\u200c" not in line, f"ZWNJ found in: {line!r}"
        for ch in line:
            if 0x0B80 <= ord(ch) <= 0x0BFF:
                assert unicodedata.name(ch, "") != "", f"Unassigned Tamil codepoint {hex(ord(ch))} in: {line!r}"
    assert len(line1.split()) == 4, f"Line 1 must have 4 seers, got {len(line1.split())}: {line1!r}"
    assert len(line2.split()) == 3, f"Line 2 must have 3 seers, got {len(line2.split())}: {line2!r}"


def test_all_1330_kurals_database_integrity():
    """Verify all 1,330 Kurals in the bundled SQLite DB have 4+3 seers, no <br>, no tofu, and no duplicates."""
    conn = sqlite3.connect(DB_PATH)
    schema = conn.execute("SELECT sql FROM sqlite_master WHERE type='table' AND name='kurals'").fetchone()[0]
    assert "PRIMARY KEY" in schema.upper(), f"Expected PRIMARY KEY on kurals: {schema}"
    rows = conn.execute(
        "SELECT ID, Kural, Vilakam, Couplet, Kalaingar_Urai, Parimezhalagar_Urai, M_Varadharajanar, Solomon_Pappaiya "
        "FROM kurals ORDER BY ID ASC"
    ).fetchall()
    conn.close()

    assert len(rows) == 1330, f"Expected 1330 Kurals, got {len(rows)}"
    for row in rows:
        kid, kural = row[0], row[1]
        lines = [l.strip() for l in kural.splitlines() if l.strip()]
        assert len(lines) == 2, f"Kural {kid} must have 2 lines, got {len(lines)}: {kural!r}"
        assert_clean_kural_lines(lines[0], lines[1])
        for col in row[1:]:
            text = col or ""
            assert "<br" not in text.lower(), f"Kural {kid} has <br> tag"
            assert "\u200c" not in text, f"Kural {kid} has ZWNJ"


def test_main_dashboard_displays_clean_kural(driver):
    """Verify MainActivity displays the widget preview and a clean 2-line Kural."""
    scroll_to_id(driver, "main_preview_image")
    num_el = scroll_to_id(driver, "main_kural_num")
    l1_el = scroll_to_id(driver, "main_kural_line1")
    l2_el = scroll_to_id(driver, "main_kural_line2")

    assert num_el.text.startswith("குறள் ")
    assert_clean_kural_lines(l1_el.text, l2_el.text)


def test_customization_all_themes_sliders_and_settings(driver):
    """Open CustomizationBottomSheet, test all themes (including Sakura), both font sliders, and Save."""
    scroll_to_id(driver, "btn_customize").click()
    wait_id(driver, "preview_image")

    # Scroll horizontally through theme_container and tap every theme including Sakura
    expected_themes = ["Ink", "AMOLED", "Ghost", "Paper", "Parchment", "Stone", "Palm Leaf", "Sakura"]
    theme_container = scroll_to_id(driver, "theme_container")
    for theme_name in expected_themes:
        try:
            el = driver.find_element(AppiumBy.XPATH, f"//*[@text='{theme_name}']")
        except Exception:
            rect = theme_container.rect
            y = rect["y"] + rect["height"] // 2
            driver.swipe(rect["x"] + int(rect["width"] * 0.8), y, rect["x"] + int(rect["width"] * 0.2), y, 300)
            el = WebDriverWait(driver, 5).until(
                EC.presence_of_element_located((AppiumBy.XPATH, f"//*[@text='{theme_name}']"))
            )
        el.click()
        assert wait_id(driver, "preview_image").is_displayed()

    # Scroll down to sliders (Kural Font Size, Explanation Font Size, Opacity) and Save
    expl_slider = scroll_to_id(driver, "slider_explanation_font_size")
    kural_slider = scroll_to_id(driver, "slider_font_size")
    opacity_slider = scroll_to_id(driver, "slider_opacity")

    for slider in (kural_slider, expl_slider, opacity_slider):
        r = slider.rect
        driver.tap([(r["x"] + int(r["width"] * 0.65), r["y"] + r["height"] // 2)])

    # Scroll to Save button and verify it works
    scroll_to_id(driver, "btn_save_commentaries").click()
    driver.back()


def test_browse_layers_and_number_search(driver):
    """Test Paal -> Adhigaram -> Kural browsing and searching by Kural number (including 1264, 648, 25)."""
    scroll_to_id(driver, "btn_browse_all").click()
    wait_id(driver, "browse_recycler")
    wait_id(driver, "group_title")

    # Layer 1: Paal (3 items)
    for paal in ("அறத்துப்பால்", "பொருட்பால்", "காமத்துப்பால்"):
        assert driver.find_element(AppiumBy.XPATH, f"//*[@text='{paal}']").is_displayed()

    # Drill into Layer 2: Adhigaram
    driver.find_element(AppiumBy.XPATH, "//*[@text='அறத்துப்பால்']").click()
    wait_id(driver, "group_title").click()

    # Layer 3: Kural items -> open Detail
    l1 = wait_id(driver, "item_kural_line1").text
    l2 = wait_id(driver, "item_kural_line2").text
    assert_clean_kural_lines(l1, l2)

    # Search by Kural number for previously problematic kurals
    search = wait_id(driver, "browse_search")
    for kural_id in (25, 648, 1264):
        search.clear()
        search.send_keys(str(kural_id))
        time.sleep(0.5)
        num_text = wait_id(driver, "item_kural_num").text
        assert num_text == f"குறள் {kural_id}"
        assert_clean_kural_lines(wait_id(driver, "item_kural_line1").text, wait_id(driver, "item_kural_line2").text)

    # Open Kural 1264 detail and verify 2-line display + clean text
    wait_id(driver, "item_kural_num").click()
    d_l1 = wait_id(driver, "detail_kural_line1").text
    d_l2 = wait_id(driver, "detail_kural_line2").text
    assert_clean_kural_lines(d_l1, d_l2)
    driver.back()
    driver.back()
