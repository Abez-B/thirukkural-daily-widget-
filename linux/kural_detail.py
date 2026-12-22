#!/usr/bin/env python3
import sqlite3
import json
import re
import subprocess
from datetime import date
from pathlib import Path

def clean_text(raw: str) -> str:
    if not raw:
        return ""
    text = re.sub(r"<br\s*/?>", "\n", raw, flags=re.IGNORECASE)
    text = text.replace("\u200c", "").replace("\u200b", "").replace("\u200d", "")
    text = text.replace("\u0ba7", "\u0bbf").replace("\u0ba6வ்ருஉம்", "வெரூஉம்")
    return text.strip()

def main():
    base_dir = Path(__file__).parent
    cycle_file = base_dir / "kural_cycle.json"
    db_file = base_dir / "thirukural.db"

    with open(cycle_file, "r") as f:
        cycle_data = json.load(f)
    
    epoch_date = date.fromisoformat(cycle_data["epoch_date"])
    cycle_length = cycle_data["cycle_length"]
    order = cycle_data["order"]

    today = date.today()
    days_since_epoch = (today - epoch_date).days
    day_index = ((days_since_epoch % cycle_length) + cycle_length) % cycle_length
    kural_id = order[day_index]

    conn = sqlite3.connect(db_file)
    conn.row_factory = sqlite3.Row
    cursor = conn.cursor()
    cursor.execute("SELECT Kural, Transliteration, Couplet, Vilakam, Kalaingar_Urai FROM kurals WHERE ID = ?", (kural_id,))
    row = cursor.fetchone()
    conn.close()

    if not row:
        subprocess.run(["notify-send", "Thirukkural", "Kural not found."])
        return

    text = (f"<b>{clean_text(row['Kural'])}</b>\n\n"
            f"<i>{clean_text(row['Transliteration'])}</i>\n\n"
            f"<b>Couplet:</b>\n{clean_text(row['Couplet'])}\n\n"
            f"<b>Vilakam:</b>\n{clean_text(row['Vilakam'])}\n\n"
            f"<b>Kalaingar Urai:</b>\n{clean_text(row['Kalaingar_Urai'])}")
            
    # Use zenity for a lightweight info dialog
    subprocess.run(["zenity", "--info", "--title=Thirukkural Daily", "--text=" + text, "--width=400"])

if __name__ == "__main__":
    main()
