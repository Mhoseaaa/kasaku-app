package id.kasaku.app.sync

/**
 * Permanent, generic Google Apps Script thin bridge for Kasaku.
 * All parsing, formulas, and tab styling live in Android Kotlin code so future updates
 * ship via normal in-app OTA updates without redeploying Apps Script.
 */
object KasakuAppsScriptTemplate {
    const val CODE_GS: String = """// Kasaku Permanent Thin Bridge v7 — pasang 1x untuk selamanya
// Semua logika baca, parsing, rumus, dan styling tab kini dikirim otomatis dari aplikasi Kasaku.
// Opsional: isi SECRET_TOKEN agar hanya HP kamu & partner yang bisa sinkron.
const SECRET_TOKEN = "";
const DATA_SHEET = "_kasaku_sync_data";
const MAX_READ_ROWS = 500;
const MAX_READ_COLS = 16;

function doPost(e) {
  try {
    const body = JSON.parse((e && e.postData && e.postData.contents) || "{}");
    if (SECRET_TOKEN && body.secretToken !== SECRET_TOKEN) {
      return jsonOut({ ok: false, error: "Secret token tidak cocok" });
    }

    const activeSs = SpreadsheetApp.getActiveSpreadsheet();
    const mode = body.mode || "sync";

    if (mode === "pull") {
      const readList = Array.isArray(body.readTabs) && body.readTabs.length > 0 ? body.readTabs : ["Penjualan"];
      return jsonOut({
        ok: true,
        serverTimeMillis: Date.now(),
        remoteRows: readSyncRows(activeSs),
        rawTabs: readRawTabs(activeSs, readList),
      });
    }

    if (mode === "read_raw_tabs") {
      const targetSs = resolveTargetSpreadsheet(activeSs, body.legacySheetUrl);
      const availableTabs = targetSs.getSheets().map(function(s) { return s.getName(); });
      return jsonOut({
        ok: true,
        serverTimeMillis: Date.now(),
        availableTabs: availableTabs,
        rawTabs: readRawTabs(targetSs, null),
      });
    }

    const existingRows = readSyncRows(activeSs);
    const byKey = {};
    existingRows.forEach(function(r) {
      byKey[r.tableName + "|" + r.rowId] = r;
    });
    (body.pushedRows || []).forEach(function(r) {
      byKey[r.tableName + "|" + r.rowId] = {
        tableName: r.tableName,
        rowId: r.rowId,
        updatedAt: Number(r.updatedAt || 0),
        deletedAt: r.deletedAt === undefined || r.deletedAt === null ? null : Number(r.deletedAt),
        payloadJson: String(r.payloadJson || "{}"),
      };
    });
    const merged = Object.keys(byKey).sort().map(function(k) { return byKey[k]; });
    writeSyncRows(activeSs, merged);

    if (Array.isArray(body.deleteTabs)) {
      body.deleteTabs.forEach(function(tabName) {
        const sh = activeSs.getSheetByName(String(tabName));
        if (sh && activeSs.getSheets().length > 1) {
          try { activeSs.deleteSheet(sh); } catch (_) {}
        }
      });
    }

    if (Array.isArray(body.sheets) && body.sheets.length > 0) {
      body.sheets.forEach(function(spec) {
        if (spec && spec.name && Array.isArray(spec.rows) && spec.rows.length > 0) {
          writeGenericSheet(activeSs, spec);
        }
      });
    }

    return jsonOut({ ok: true, serverTimeMillis: Date.now(), remoteRows: merged });
  } catch (err) {
    return jsonOut({ ok: false, error: String(err && err.message ? err.message : err) });
  }
}

function resolveTargetSpreadsheet(activeSs, rawUrl) {
  const s = String(rawUrl || "").trim();
  if (!s) return activeSs;
  const match = s.match(/\/d\/([a-zA-Z0-9-_]+)/);
  const id = match ? match[1] : (/^[a-zA-Z0-9-_]{20,}$/.test(s) ? s : "");
  if (!id) throw new Error("Link Spreadsheet lama tidak valid. Salin URL lengkap Google Sheet.");
  return SpreadsheetApp.openById(id);
}

function readRawTabs(ss, onlyNames) {
  const out = {};
  const sheets = Array.isArray(onlyNames) && onlyNames.length > 0
    ? onlyNames.map(function(n) { return ss.getSheetByName(String(n)); }).filter(Boolean)
    : ss.getSheets().filter(function(s) { return s.getName() !== DATA_SHEET; });

  sheets.forEach(function(sh) {
    const lastRow = Math.min(sh.getLastRow(), MAX_READ_ROWS);
    const lastCol = Math.min(sh.getLastColumn(), MAX_READ_COLS);
    if (lastRow < 1 || lastCol < 1) {
      out[sh.getName()] = [];
      return;
    }
    const vals = sh.getRange(1, 1, lastRow, lastCol).getValues();
    out[sh.getName()] = vals.map(function(row) {
      return row.map(cellToString);
    });
  });
  return out;
}

function cellToString(v) {
  if (v === null || v === undefined) return "";
  if (v instanceof Date && !isNaN(v.getTime())) {
    return Utilities.formatDate(v, "Asia/Jakarta", "yyyy-MM-dd");
  }
  if (typeof v === "boolean") return v ? "TRUE" : "FALSE";
  if (typeof v === "number") return isNaN(v) ? "" : String(v);
  return String(v);
}

function getOrCreateSheet(ss, name) {
  return ss.getSheetByName(name) || ss.insertSheet(name);
}

function readSyncRows(ss) {
  const sh = ss.getSheetByName(DATA_SHEET);
  if (!sh) return [];
  const lastRow = sh.getLastRow();
  if (lastRow < 2) return [];
  const out = [];
  sh.getRange(2, 1, lastRow - 1, 5).getValues().forEach(function(r) {
    if (!r[0] || !r[1]) return;
    out.push({
      tableName: String(r[0]),
      rowId: String(r[1]),
      updatedAt: Number(r[2] || 0),
      deletedAt: r[3] === "" || r[3] === null ? null : Number(r[3]),
      payloadJson: String(r[4] || "{}"),
    });
  });
  return out;
}

function writeSyncRows(ss, rows) {
  const sh = getOrCreateSheet(ss, DATA_SHEET);
  sh.clearContents();
  sh.getRange(1, 1, 1, 5).setValues([["tableName", "rowId", "updatedAt", "deletedAt", "payloadJson"]]);
  if (rows.length > 0) {
    const data = rows.map(function(r) {
      return [r.tableName, r.rowId, r.updatedAt, r.deletedAt === null ? "" : r.deletedAt, r.payloadJson];
    });
    sh.getRange(2, 1, data.length, 5).setValues(data);
  }
  try { sh.hideSheet(); } catch (_) {}
}

function writeGenericSheet(ss, spec) {
  const sh = getOrCreateSheet(ss, spec.name);
  sh.clear();
  const rows = spec.rows;
  const cols = rows.reduce(function(m, r) { return Math.max(m, r.length); }, 1);
  const padded = rows.map(function(r) {
    const copy = r.map(function(cell) {
      const s = String(cell === undefined || cell === null ? "" : cell);
      return /^-?\d+(\.\d+)?$/.test(s) ? Number(s) : s;
    });
    while (copy.length < cols) copy.push("");
    return copy;
  });

  const n = padded.length;
  sh.getRange(1, 1, n, cols).setValues(padded);
  sh.getRange(1, 1, 1, cols)
    .setBackground(spec.headerColor || "#FFD23F")
    .setFontColor("#141414")
    .setFontWeight("bold");
  sh.setFrozenRows(1);

  if (n > 1) {
    const statusCols = Array.isArray(spec.statusCols) ? spec.statusCols : [];
    const bgs = [];
    for (let r = 1; r < n; r++) {
      const baseBg = (r % 2 === 1) ? "#FFFFFF" : "#FAF6EE";
      const rowBg = [];
      for (let c = 0; c < cols; c++) {
        let cellBg = baseBg;
        if (statusCols.indexOf(c + 1) >= 0) {
          const val = String(padded[r][c] || "").toUpperCase();
          if (val === "RESTOCK") cellBg = "#FF6B9D";
          else if (val === "AMAN" || val === "YA" || val === "LUNAS" || val === "CONFIRMED") cellBg = "#2EC4B6";
          else if (val === "BELUM" || val === "DRAFT") cellBg = "#FFD23F";
        }
        rowBg.push(cellBg);
      }
      bgs.push(rowBg);
    }
    sh.getRange(2, 1, n - 1, cols).setBackgrounds(bgs);

    if (Array.isArray(spec.formulaColumns)) {
      spec.formulaColumns.forEach(function(fc) {
        if (!fc || !fc.col || !fc.template || fc.col > cols) return;
        const formulas = [];
        for (let i = 2; i <= n; i++) {
          formulas.push([String(fc.template).replace(/\{r\}/g, String(i))]);
        }
        try { sh.getRange(2, fc.col, n - 1, 1).setFormulas(formulas); } catch (_) {}
      });
    }

    if (Array.isArray(spec.currencyCols)) {
      const fmt = spec.currencyFormat || '"Rp "#,##0';
      spec.currencyCols.forEach(function(col) {
        if (col <= cols) sh.getRange(2, col, n - 1, 1).setNumberFormat(fmt);
      });
    }
    if (Array.isArray(spec.percentCols)) {
      spec.percentCols.forEach(function(col) {
        if (col <= cols) sh.getRange(2, col, n - 1, 1).setNumberFormat("0.0%");
      });
    }
  }

  try { sh.autoResizeColumns(1, cols); } catch (_) {}
}

function jsonOut(obj) {
  return ContentService
    .createTextOutput(JSON.stringify(obj))
    .setMimeType(ContentService.MimeType.JSON);
}
"""
}
