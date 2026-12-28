"""Builds the PDF guides from the Markdown files. Needs: pip install reportlab, DejaVu fonts."""
from pathlib import Path
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import KeepTogether, PageBreak, Paragraph, Preformatted, SimpleDocTemplate, Spacer

F = "/usr/share/fonts/truetype/dejavu/"
for name, file in (("S", "DejaVuSans"), ("B", "DejaVuSans-Bold"), ("M", "DejaVuSansMono")):
    pdfmetrics.registerFont(TTFont(name, F + file + ".ttf"))
BLUE = colors.HexColor("#0369a1")
body = ParagraphStyle("body", fontName="S", fontSize=10.5, leading=15, spaceAfter=6)
item = ParagraphStyle("item", parent=body, leftIndent=14, bulletIndent=2, spaceAfter=3)
title = ParagraphStyle("title", fontName="B", fontSize=22, leading=28, textColor=BLUE, spaceAfter=14)
head = ParagraphStyle("head", fontName="B", fontSize=14, leading=19, textColor=BLUE, spaceBefore=12, spaceAfter=6, keepWithNext=1)
code = ParagraphStyle("code", fontName="M", fontSize=8.8, leading=12, backColor=colors.HexColor("#f1f5f9"),
                      borderPadding=6, leftIndent=6, spaceBefore=6, spaceAfter=12)


def build(lang, contents):
    here = Path(__file__).parent
    lines = (here / f"guide_{lang}.md").read_text(encoding="utf-8").splitlines()
    story, block = [], None
    chapters = [l[3:] for l in lines if l.startswith("## ")]
    for line in lines:
        if line.startswith("```"):
            if block is None:
                block = []
            else:
                story.append(KeepTogether([Preformatted("\n".join(block), code)]))
                block = None
        elif block is not None:
            block.append(line)
        elif line.startswith("## "):
            story.append(Paragraph(escape(line[3:]), head))
        elif line.startswith("# "):
            story.append(Paragraph(escape(line[2:]), title))
            story.append(Paragraph(contents, head))
            story += [Paragraph(escape(c), item, bulletText="•") for c in chapters]
            story.append(PageBreak())
        elif line.startswith("- "):
            story.append(Paragraph(escape(line[2:]), item, bulletText="•"))
        elif line[:1].isdigit() and line[1:3] == ". ":
            story.append(Paragraph(escape(line[3:]), item, bulletText=line[:2]))
        elif line.strip():
            story.append(Paragraph(escape(line), body))

    def page(canvas, doc):
        canvas.setFont("S", 8)
        canvas.drawRightString(A4[0] - 18 * mm, 10 * mm, f"Navet Popup · {doc.page}")

    SimpleDocTemplate(str(here / f"NavetPopup_guide_{lang}.pdf"), pagesize=A4, leftMargin=18 * mm,
                      rightMargin=18 * mm, topMargin=16 * mm, bottomMargin=18 * mm,
                      title="Navet Popup").build(story, onFirstPage=page, onLaterPages=page)


build("sv", "Innehåll")
build("en", "Contents")
