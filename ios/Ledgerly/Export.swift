import UIKit
import SwiftUI

// MARK: - 最小 ZIP 写入器（stored，无压缩，OOXML 可用）
struct ZipWriter {
    private var entries: [(name: String, data: Data)] = []
    mutating func add(_ name: String, _ data: Data) { entries.append((name, data)) }
    mutating func add(_ name: String, _ text: String) { add(name, Data(text.utf8)) }

    private func crc32(_ data: Data) -> UInt32 {
        var table: [UInt32] = []
        for i in 0..<256 {
            var c = UInt32(i)
            for _ in 0..<8 { c = (c & 1) != 0 ? (0xEDB88320 ^ (c >> 1)) : (c >> 1) }
            table.append(c)
        }
        var crc: UInt32 = 0xFFFFFFFF
        for b in data { crc = table[Int((crc ^ UInt32(b)) & 0xFF)] ^ (crc >> 8) }
        return crc ^ 0xFFFFFFFF
    }

    func finish() -> Data {
        var out = Data()
        var central = Data()
        func u16(_ v: Int, _ d: inout Data) { var x = UInt16(v).littleEndian; d.append(Data(bytes: &x, count: 2)) }
        func u32(_ v: UInt32, _ d: inout Data) { var x = v.littleEndian; d.append(Data(bytes: &x, count: 4)) }
        for e in entries {
            let nameData = Data(e.name.utf8)
            let crc = crc32(e.data)
            let offset = out.count
            u32(0x04034b50, &out); u16(20, &out); u16(0x0800, &out); u16(0, &out)
            u16(0, &out); u16(0x21, &out); u32(crc, &out)
            u32(UInt32(e.data.count), &out); u32(UInt32(e.data.count), &out)
            u16(nameData.count, &out); u16(0, &out)
            out.append(nameData); out.append(e.data)
            u32(0x02014b50, &central); u16(20, &central); u16(20, &central)
            u16(0x0800, &central); u16(0, &central); u16(0, &central); u16(0x21, &central)
            u32(crc, &central); u32(UInt32(e.data.count), &central); u32(UInt32(e.data.count), &central)
            u16(nameData.count, &central); u16(0, &central); u16(0, &central)
            u16(0, &central); u16(0, &central); u32(0, &central); u32(UInt32(offset), &central)
            central.append(nameData)
        }
        let centralOffset = out.count
        out.append(central)
        u32(0x06054b50, &out); u16(0, &out); u16(0, &out)
        u16(entries.count, &out); u16(entries.count, &out)
        u32(UInt32(central.count), &out); u32(UInt32(centralOffset), &out); u16(0, &out)
        return out
    }
}

private func xmlEsc(_ s: String) -> String {
    s.replacingOccurrences(of: "&", with: "&amp;")
     .replacingOccurrences(of: "<", with: "&lt;")
     .replacingOccurrences(of: ">", with: "&gt;")
     .replacingOccurrences(of: "\"", with: "&quot;")
}

enum ExportFormat: String, CaseIterable {
    case pdf = "PDF 文档"
    case word = "Word 文档"
    case excel = "Excel 表格"
    case csv = "CSV 表格"
    case png = "图片 PNG"
    var ext: String {
        switch self { case .pdf: return "pdf"; case .word: return "docx"
        case .excel: return "xlsx"; case .csv: return "csv"; case .png: return "png" }
    }
}

struct Exporter {
    let title: String
    let records: [ExpenseRecord]
    var total: Double { records.reduce(0) { $0 + $1.amount } }

    func fileURL(format: ExportFormat) async -> URL? {
        let name = "Ledgerly-\(title.replacingOccurrences(of: " ", with: ""))-\(todayStr()).\(format.ext)"
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(name)
        let data: Data?
        switch format {
        case .csv: data = csvData()
        case .excel: data = xlsxData()
        case .word: data = docxData()
        case .png: data = pngData()
        case .pdf: data = await pdfData()
        }
        guard let data else { return nil }
        try? data.write(to: url)
        return url
    }

    func csvData() -> Data {
        var s = "\u{FEFF}日期,类别,金额,说明,凭证数\n"
        for r in records {
            let note = r.note.replacingOccurrences(of: "\"", with: "\"\"")
            s += "\(r.date),\(r.cat),\(String(format: "%.2f", r.amount)),\"\(note)\",\(r.imgCount)\n"
        }
        s += "合计,,\(String(format: "%.2f", total)),共 \(records.count) 笔,\n"
        return Data(s.utf8)
    }

    func xlsxData() -> Data {
        func cell(_ ref: String, _ value: String, numeric: Bool = false) -> String {
            numeric
                ? "<c r=\"\(ref)\"><v>\(value)</v></c>"
                : "<c r=\"\(ref)\" t=\"inlineStr\"><is><t>\(xmlEsc(value))</t></is></c>"
        }
        var rows = "<row r=\"1\">" + cell("A1", title) + "</row>"
        rows += "<row r=\"2\">" + ["日期", "类别", "金额", "说明", "凭证数"].enumerated()
            .map { cell("\(["A","B","C","D","E"][$0.offset])2", $0.element) }.joined() + "</row>"
        for (i, r) in records.enumerated() {
            let n = i + 3
            rows += "<row r=\"\(n)\">"
                + cell("A\(n)", r.date) + cell("B\(n)", r.cat)
                + cell("C\(n)", String(format: "%.2f", r.amount), numeric: true)
                + cell("D\(n)", r.note) + cell("E\(n)", "\(r.imgCount)", numeric: true)
                + "</row>"
        }
        let last = records.count + 3
        rows += "<row r=\"\(last)\">" + cell("A\(last)", "合计")
            + cell("C\(last)", String(format: "%.2f", total), numeric: true)
            + cell("D\(last)", "共 \(records.count) 笔") + "</row>"
        var zip = ZipWriter()
        zip.add("[Content_Types].xml", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>
        """)
        zip.add("_rels/.rels", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>
        """)
        zip.add("xl/workbook.xml", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="报销明细" sheetId="1" r:id="rId1"/></sheets></workbook>
        """)
        zip.add("xl/_rels/workbook.xml.rels", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>
        """)
        zip.add("xl/worksheets/sheet1.xml", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><cols><col min="1" max="1" width="14"/><col min="2" max="2" width="10"/><col min="3" max="3" width="12"/><col min="4" max="4" width="40"/><col min="5" max="5" width="10"/></cols><sheetData>\(rows)</sheetData></worksheet>
        """)
        return zip.finish()
    }

    func docxData() -> Data {
        func para(_ text: String, bold: Bool = false, size: Int = 22) -> String {
            "<w:p><w:r><w:rPr>\(bold ? "<w:b/>" : "")<w:sz w:val=\"\(size)\"/></w:rPr><w:t xml:space=\"preserve\">\(xmlEsc(text))</w:t></w:r></w:p>"
        }
        func cellPara(_ text: String, bold: Bool = false) -> String {
            "<w:tc><w:p><w:r><w:rPr>\(bold ? "<w:b/>" : "")<w:sz w:val=\"20\"/></w:rPr><w:t xml:space=\"preserve\">\(xmlEsc(text))</w:t></w:r></w:p></w:tc>"
        }
        var table = "<w:tbl><w:tblPr><w:tblBorders>"
            + ["top", "left", "bottom", "right", "insideH", "insideV"]
                .map { "<w:\($0) w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/>" }.joined()
            + "</w:tblBorders></w:tblPr>"
        table += "<w:tr>" + ["日期", "类别", "金额", "说明"].map { cellPara($0, bold: true) }.joined() + "</w:tr>"
        for r in records {
            table += "<w:tr>" + cellPara(r.date) + cellPara(r.cat)
                + cellPara(fmtMoney(r.amount)) + cellPara(r.note) + "</w:tr>"
        }
        table += "<w:tr>" + cellPara("合计", bold: true) + cellPara("")
            + cellPara(fmtMoney(total), bold: true) + cellPara("共 \(records.count) 笔") + "</w:tr></w:tbl>"
        let document = """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>
        \(para(title, bold: true, size: 36))
        \(para("总金额 \(fmtMoney(total)) · 共 \(records.count) 笔 · 导出日期 \(todayStr())"))
        \(table)
        </w:body></w:document>
        """
        var zip = ZipWriter()
        zip.add("[Content_Types].xml", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>
        """)
        zip.add("_rels/.rels", """
        <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
        <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>
        """)
        zip.add("word/document.xml", document)
        return zip.finish()
    }

    func pngData() -> Data? {
        let width: CGFloat = 900
        let rowH: CGFloat = 44
        let height = 260 + CGFloat(records.count) * rowH + 80
        let renderer = UIGraphicsImageRenderer(size: CGSize(width: width, height: height))
        let img = renderer.image { ctx in
            UIColor(red: 0xF4/255, green: 0xF1/255, blue: 0xEA/255, alpha: 1).setFill()
            ctx.fill(CGRect(x: 0, y: 0, width: width, height: height))
            let ink = UIColor(red: 0x26/255, green: 0x26/255, blue: 0x24/255, alpha: 1)
            let accent = UIColor(red: 0xD9/255, green: 0x77/255, blue: 0x57/255, alpha: 1)
            title.draw(at: CGPoint(x: 48, y: 44),
                       withAttributes: [.font: UIFont.boldSystemFont(ofSize: 40), .foregroundColor: ink])
            "总金额 \(fmtMoney(total)) · 共 \(records.count) 笔".draw(
                at: CGPoint(x: 48, y: 104),
                withAttributes: [.font: UIFont.boldSystemFont(ofSize: 34), .foregroundColor: accent])
            var y: CGFloat = 190
            for r in records {
                "\(r.date)  \(r.cat)  \(r.note)".draw(at: CGPoint(x: 48, y: y),
                    withAttributes: [.font: UIFont.systemFont(ofSize: 26), .foregroundColor: ink])
                let amt = fmtMoney(r.amount)
                let w = (amt as NSString).size(withAttributes: [.font: UIFont.boldSystemFont(ofSize: 26)]).width
                amt.draw(at: CGPoint(x: width - 48 - w, y: y),
                    withAttributes: [.font: UIFont.boldSystemFont(ofSize: 26), .foregroundColor: ink])
                y += rowH
            }
        }
        return img.pngData()
    }

    func pdfData() async -> Data? {
        let page = CGRect(x: 0, y: 0, width: 595, height: 842) // A4
        let renderer = UIGraphicsPDFRenderer(bounds: page)
        // 先下载凭证图
        var vouchers: [(ExpenseRecord, [UIImage])] = []
        for r in records where r.imgCount > 0 {
            var imgs: [UIImage] = []
            for n in 1...r.imgCount {
                if let img = await APIClient.shared.image(path: "/api/records/\(r.id)/image?n=\(n)") {
                    imgs.append(img)
                }
            }
            if !imgs.isEmpty { vouchers.append((r, imgs)) }
        }
        let ink = UIColor(red: 0x26/255, green: 0x26/255, blue: 0x24/255, alpha: 1)
        let accent = UIColor(red: 0xD9/255, green: 0x77/255, blue: 0x57/255, alpha: 1)
        return renderer.pdfData { ctx in
            ctx.beginPage()
            title.draw(at: CGPoint(x: 48, y: 48),
                       withAttributes: [.font: UIFont.boldSystemFont(ofSize: 24), .foregroundColor: ink])
            "总金额 \(fmtMoney(total)) · 共 \(records.count) 笔 · \(todayStr())".draw(
                at: CGPoint(x: 48, y: 92),
                withAttributes: [.font: UIFont.systemFont(ofSize: 14), .foregroundColor: accent])
            // 类别环形图（正圆）
            let byCat = Dictionary(grouping: records, by: \.cat)
                .map { ($0.key, $0.value.reduce(0) { $0 + $1.amount }) }
                .sorted { $0.1 > $1.1 }
            let center = CGPoint(x: 160, y: 260)
            let radius: CGFloat = 90
            var start = -CGFloat.pi / 2
            if total > 0 {
                for (cat, amt) in byCat where amt > 0 {
                    let sweep = CGFloat(amt / total) * 2 * .pi
                    let path = UIBezierPath()
                    path.addArc(withCenter: center, radius: radius,
                                startAngle: start, endAngle: start + sweep, clockwise: true)
                    UIColor(catColors[cat] ?? .gray).setStroke()
                    path.lineWidth = 34
                    path.stroke()
                    start += sweep
                }
            }
            let totalText = fmtMoney(total)
            let tw = (totalText as NSString).size(withAttributes: [.font: UIFont.boldSystemFont(ofSize: 18)]).width
            totalText.draw(at: CGPoint(x: center.x - tw / 2, y: center.y - 12),
                           withAttributes: [.font: UIFont.boldSystemFont(ofSize: 18), .foregroundColor: ink])
            var ly: CGFloat = 180
            for (cat, amt) in byCat {
                UIColor(catColors[cat] ?? .gray).setFill()
                UIBezierPath(ovalIn: CGRect(x: 310, y: ly + 4, width: 10, height: 10)).fill()
                "\(cat)  \(fmtMoney(amt)) · \(total > 0 ? Int((amt / total * 100).rounded()) : 0)%".draw(
                    at: CGPoint(x: 330, y: ly),
                    withAttributes: [.font: UIFont.systemFont(ofSize: 13), .foregroundColor: ink])
                ly += 24
            }
            var y: CGFloat = 400
            for r in records {
                if y > 780 { ctx.beginPage(); y = 48 }
                "\(r.date)  \(r.cat)  \(r.note)".draw(at: CGPoint(x: 48, y: y),
                    withAttributes: [.font: UIFont.systemFont(ofSize: 12), .foregroundColor: ink])
                let amt = fmtMoney(r.amount)
                let w = (amt as NSString).size(withAttributes: [.font: UIFont.boldSystemFont(ofSize: 12)]).width
                amt.draw(at: CGPoint(x: 595 - 48 - w, y: y),
                    withAttributes: [.font: UIFont.boldSystemFont(ofSize: 12), .foregroundColor: ink])
                y += 22
            }
            for (r, imgs) in vouchers {
                for img in imgs {
                    ctx.beginPage()
                    "\(r.date) \(r.cat) \(fmtMoney(r.amount)) \(r.note)".draw(
                        at: CGPoint(x: 48, y: 40),
                        withAttributes: [.font: UIFont.boldSystemFont(ofSize: 14), .foregroundColor: ink])
                    let maxRect = CGRect(x: 48, y: 72, width: 499, height: 720)
                    let scale = min(maxRect.width / img.size.width, maxRect.height / img.size.height)
                    let size = CGSize(width: img.size.width * scale, height: img.size.height * scale)
                    img.draw(in: CGRect(x: (595 - size.width) / 2, y: 72, width: size.width, height: size.height))
                }
            }
        }
    }
}
