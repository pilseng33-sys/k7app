package com.seveneleven.smartbarcode

import java.time.LocalDate

// ---------------------------------------------------------------------
//  행사태그(1+1 / 2+1 ...) 글자 해석 - 마스터모드용 준비 파일 (아직 앱에 넣지 않음)
//  사진으로 배운 태그 모양: 왼쪽 위 큰 "1+1", 오른쪽 위 "기간행사 12.1~12.15",
//  "세븐APP 쏙옥보관", 빨간 "교차", 제품명(두 줄로 나뉨), "2개", 묶음가격 "2,500원", 바코드 13자리 숫자
//  파이썬 시험판(tag_parser.py, test_tag.py)에서 11개 경우 모두 통과
// ---------------------------------------------------------------------
data class PromoTag(
    val type: String? = null,            // "1+1", "2+1" ...
    val start: LocalDate? = null,
    val end: LocalDate? = null,
    val halfMonth: Boolean = false,      // 1일 시작 ~ 15일 종료 (마스터모드 등록 대상)
    val barcode: String? = null,         // 13자리 숫자
    val barcodeOk: Boolean = false,      // EAN-13 검산 통과
    val barcodeFixed: String? = null,    // 끝자리만 틀렸을 때의 추정 바코드 (확인 필요)
    val name: String? = null,
    val qty: Int? = null,                // 묶음 개수 ("2개")
    val price: Int? = null,              // 묶음 가격 ("2,500원")
    val cross: Boolean = false,          // "교차" 표시
    val app: Boolean = false             // "세븐APP 쏙옥보관" 표시
)

fun ean13Ok(c: String): Boolean {
    if (c.length != 13 || !c.all { it.isDigit() }) return false
    var s = 0
    for (i in 0 until 12) s += (c[i] - '0') * (if (i % 2 == 0) 1 else 3)
    return (10 - s % 10) % 10 == (c[12] - '0')
}

private fun ean13WithCheck(c12: String): String {
    var s = 0
    for (i in 0 until 12) s += (c12[i] - '0') * (if (i % 2 == 0) 1 else 3)
    return c12 + ((10 - s % 10) % 10).toString()
}

fun parsePromoTag(text: String, today: LocalDate = LocalDate.now()): PromoTag {
    val lines = text.replace("\r", "").split("\n").map { it.trim() }.filter { it.isNotEmpty() }
    val flat = lines.joinToString(" ")

    // 1) 행사 종류 (끝자리 1 이 } ] l I | 로 읽히는 경우 보정)
    var type: String? = null
    Regex("""([1-3])\s*[+＋]\s*([1-3lI|}\]])""").find(flat)?.let { m ->
        val a = m.groupValues[1]
        val b = m.groupValues[2].let { if ("lI|}]".contains(it)) "1" else it }
        type = "$a+$b"
    }

    // 2) 기간 12.1~12.15 (점 대신 - / 공백도 허용)
    var start: LocalDate? = null
    var end: LocalDate? = null
    var half = false
    Regex("""(\d{1,2})\s*[.\-/ ]\s*(\d{1,2})\s*[~∼～\-–]\s*(\d{1,2})\s*[.\-/ ]\s*(\d{1,2})""").find(flat)?.let { m ->
        val v = m.groupValues.drop(1).map { it.toInt() }
        val m1 = v[0]; val d1 = v[1]; val m2 = v[2]; val d2 = v[3]
        if (m1 in 1..12 && m2 in 1..12 && d1 in 1..31 && d2 in 1..31) {
            var y = today.year
            if (today.monthValue == 12 && m1 == 1) y += 1
            if (today.monthValue == 1 && m1 == 12) y -= 1
            try {
                val s = LocalDate.of(y, m1, d1)
                val e = LocalDate.of(if (m2 < m1) y + 1 else y, m2, d2)
                if (!e.isBefore(s)) {
                    start = s
                    end = e
                    half = (m1 == m2 && d1 == 1 && d2 == 15)
                }
            } catch (_: Exception) {
            }
        }
    }

    // 3) 바코드 13자리 (사이에 공백이 끼어도 붙여서 검사, EAN-13 검산으로 확인)
    val cands = ArrayList<String>()
    for (chunk in Regex("""[0-9OoIl|\s]{13,20}""").findAll(flat)) {
        val t = chunk.value.map { ch ->
            when (ch) {
                'O', 'o' -> '0'
                'I', 'l', '|' -> '1'
                else -> ch
            }
        }.joinToString("").replace(" ", "").replace("\t", "").replace("\n", "")
        for (mm in Regex("""\d{13}""").findAll(t)) cands.add(mm.value)
    }
    var barcode: String? = null
    var barcodeOk = false
    var barcodeFixed: String? = null
    val good = cands.firstOrNull { ean13Ok(it) }
    if (good != null) {
        barcode = good
        barcodeOk = true
    } else if (cands.isNotEmpty()) {
        barcode = cands[0]
        barcodeFixed = ean13WithCheck(cands[0].substring(0, 12))
    }

    // 4) 개수 / 가격 (묶음 가격: 1+1 은 2개 2,500원)
    val qty = Regex("""(\d)\s*개""").find(flat)?.groupValues?.get(1)?.toIntOrNull()
    val prices = ArrayList<Int>()
    for (mm in Regex("""(\d{1,3}(?:[,.]\d{3})+|\d{3,5})\s*원?""").findAll(flat)) {
        val raw = mm.groupValues[1]
        val digits = raw.replace(",", "").replace(".", "")
        if (digits.length in 3..5 && (raw.contains(",") || mm.value.contains("원"))) {
            val v = digits.toInt()
            if (v in 100..99990) prices.add(v)
        }
    }
    // "3개 3,200원 / 각 1,600원" 처럼 낱개 가격(각)이 함께 있으면 묶음 가격(앞쪽)을 쓴다
    val price: Int? = if (prices.isEmpty()) null else if (flat.contains("각") && prices.size > 1) prices.first() else prices.last()

    // 5) 표시
    val cross = flat.contains("교차")
    val app = Regex("""세븐\s*APP|쏙옥""", RegexOption.IGNORE_CASE).containsMatchIn(flat)

    // 6) 제품명: '교차' 다음 줄들부터 '개'/가격/바코드 줄 전까지 (줄바꿈으로 나뉜 이름은 붙인다)
    var startIdx: Int? = null
    for (i in lines.indices) if (lines[i].contains("교차")) startIdx = i + 1
    if (startIdx == null) {
        val nameStart = Regex("""[가-힣A-Za-z0-9]{1,8}\)\s*(?:[가-힣A-Za-z0-9]|\z)""")
        for (i in lines.indices) if (nameStart.containsMatchIn(lines[i])) { startIdx = i; break }
    }
    var name: String? = null
    if (startIdx != null) {
        val parts = ArrayList<String>()
        val stopQty = Regex("""\d\s*개""")
        val stopOther = Regex("""\d{1,3},\d{3}|원|\d{8,}""")
        for (l in lines.drop(startIdx)) {
            if (stopQty.matches(l) || stopOther.containsMatchIn(l)) break
            parts.add(l.replace(" ", ""))
        }
        if (parts.isNotEmpty()) name = parts.joinToString("")
    }

    return PromoTag(type, start, end, half, barcode, barcodeOk, barcodeFixed, name, qty, price, cross, app)
}
