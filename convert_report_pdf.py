from pathlib import Path
from docx import Document
from docx.text.paragraph import Paragraph as DocxParagraph
from docx.table import Table as DocxTable
from docx.oxml.table import CT_Tbl
from docx.oxml.text.paragraph import CT_P
from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import getSampleStyleSheet, ParagraphStyle
from reportlab.lib.units import mm
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import SimpleDocTemplate, Paragraph, Spacer, Table, TableStyle
root=Path(__file__).resolve().parent; src=next(root.joinpath('outputs').glob('*.docx')); out=root/'outputs'/(src.stem+'.pdf')
font='STSong-Light'
for p in [Path('C:/Windows/Fonts/msyh.ttf'),Path('C:/Windows/Fonts/simhei.ttf')]:
    if p.exists(): pdfmetrics.registerFont(TTFont('CN',str(p))); font='CN'; break
d=Document(src); ss=getSampleStyleSheet(); ss.add(ParagraphStyle(name='BodyCN',fontName=font,fontSize=9.4,leading=14,spaceAfter=3,firstLineIndent=18)); ss.add(ParagraphStyle(name='H1CN',fontName=font,fontSize=16,leading=21,textColor=colors.HexColor('#1f4e79'),spaceBefore=8,spaceAfter=5)); ss.add(ParagraphStyle(name='H2CN',fontName=font,fontSize=11.5,leading=15,textColor=colors.HexColor('#2f75b5'),spaceBefore=5,spaceAfter=3)); story=[]
def addp(text):
    text=text.strip()
    if not text:return
    sty='BodyCN'
    if len(text)<30 and (text.startswith(('一 ','二 ','三 ','四 ','五 ','六 ','七 ','八 ','附录')) or text=='作品简介'): sty='H1CN'
    elif text.startswith(('（一）','（二）','（三）','（四）')): sty='H2CN'
    story.append(Paragraph(text.replace('&','&amp;'),ss[sty]))
def addt(t):
    data=[[c.text.replace('&','&amp;') for c in row.cells] for row in t.rows]; n=len(data[0]); rows=[[Paragraph(x,ss['BodyCN']) for x in r] for r in data]
    tab=Table(rows,repeatRows=1,colWidths=[(175/n)*mm]*n); tab.setStyle(TableStyle([('BACKGROUND',(0,0),(-1,0),colors.HexColor('#d9e8f5')),('GRID',(0,0),(-1,-1),.35,colors.HexColor('#829ab1')),('VALIGN',(0,0),(-1,-1),'TOP'),('LEFTPADDING',(0,0),(-1,-1),2*mm),('RIGHTPADDING',(0,0),(-1,-1),2*mm),('TOPPADDING',(0,0),(-1,-1),1.5*mm),('BOTTOMPADDING',(0,0),(-1,-1),1.5*mm)])); story.extend([tab,Spacer(1,3*mm)])
for child in d.element.body.iterchildren():
    if isinstance(child,CT_P): addp(DocxParagraph(child,d).text)
    elif isinstance(child,CT_Tbl): addt(DocxTable(child,d))
def footer(c,doc):
    c.saveState(); c.setFont(font,7); c.setFillColor(colors.HexColor('#6b7280')); c.drawCentredString(105*mm,8*mm,'StudyAgent technical report · '+str(doc.page)); c.restoreState()
SimpleDocTemplate(str(out),pagesize=A4,rightMargin=16*mm,leftMargin=16*mm,topMargin=14*mm,bottomMargin=14*mm).build(story,onFirstPage=footer,onLaterPages=footer)
print(out)
