#!/usr/bin/env python3
"""Genera CV en PDF. Ejecutar: ../.cv-pdf-venv/bin/python generate_cv.py"""

from pathlib import Path

from reportlab.lib import colors
from reportlab.lib.enums import TA_LEFT
from reportlab.lib.pagesizes import letter
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import inch
from reportlab.pdfbase import pdfmetrics
from reportlab.pdfbase.ttfonts import TTFont
from reportlab.platypus import (
    ListFlowable,
    ListItem,
    Paragraph,
    SimpleDocTemplate,
    Spacer,
)

FONT_PATH = "/System/Library/Fonts/Supplemental/Arial.ttf"
FONT_BOLD_PATH = "/System/Library/Fonts/Supplemental/Arial Bold.ttf"
OUT = Path.home() / "Documents" / "CV_Desarrollador_Software.pdf"

# --- Personaliza aquí ---
NOMBRE = "Nombre Apellido"
TITULO = "Desarrollador de Software — Microservicios (Python & Java) | AWS & Kubernetes"
EMAIL = "cardres22@gmail.com"
TELEFONO = "+57 XXX XXX XXXX"
LINKEDIN = "linkedin.com/in/tu-perfil"
UBICACION = "Colombia"
# ------------------------


def register_fonts():
    pdfmetrics.registerFont(TTFont("ArialCV", FONT_PATH))
    try:
        pdfmetrics.registerFont(TTFont("ArialCV-Bold", FONT_BOLD_PATH))
    except Exception:
        pdfmetrics.registerFont(TTFont("ArialCV-Bold", FONT_PATH))


def build_styles():
    register_fonts()
    styles = getSampleStyleSheet()
    styles.add(
        ParagraphStyle(
            name="CVName",
            fontName="ArialCV-Bold",
            fontSize=18,
            leading=22,
            spaceAfter=6,
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVTitle",
            fontName="ArialCV-Bold",
            fontSize=11,
            leading=14,
            spaceAfter=4,
            textColor=colors.HexColor("#1a1a1a"),
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVContact",
            fontName="ArialCV",
            fontSize=9,
            leading=12,
            spaceAfter=12,
            textColor=colors.HexColor("#444444"),
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVSection",
            fontName="ArialCV-Bold",
            fontSize=12,
            leading=14,
            spaceBefore=10,
            spaceAfter=6,
            backColor=colors.HexColor("#f0f0f0"),
            borderPadding=4,
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVBody",
            fontName="ArialCV",
            fontSize=10,
            leading=14,
            alignment=TA_LEFT,
            spaceAfter=6,
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVJobHead",
            fontName="ArialCV-Bold",
            fontSize=10,
            leading=13,
            spaceBefore=4,
            spaceAfter=2,
        )
    )
    styles.add(
        ParagraphStyle(
            name="CVJobSub",
            fontName="ArialCV",
            fontSize=9,
            leading=11,
            textColor=colors.HexColor("#555555"),
            spaceAfter=4,
            fontStyle="italic",
        )
    )
    return styles


def bullet_list(items, style):
    return ListFlowable(
        [ListItem(Paragraph(item, style), leftIndent=12) for item in items],
        bulletType="bullet",
        start="•",
        leftIndent=14,
    )


def main():
    styles = build_styles()
    story = []
    story.append(Paragraph(NOMBRE.replace("&", "&amp;"), styles["CVName"]))
    story.append(Paragraph(TITULO, styles["CVTitle"]))
    story.append(
        Paragraph(
            f"{EMAIL} &nbsp;|&nbsp; {TELEFONO} &nbsp;|&nbsp; {UBICACION} &nbsp;|&nbsp; {LINKEDIN}",
            styles["CVContact"],
        )
    )

    story.append(Paragraph("Perfil profesional", styles["CVSection"]))
    story.append(
        Paragraph(
            "Desarrollador con alrededor de <b>5 años</b> de experiencia en <b>fintech y banca</b>, "
            "enfocado en microservicios y APIs. Aproximadamente <b>3 años</b> con Python "
            "(Django, Flask, Celery); experiencia previa con PHP y JavaScript. Evolución hacia "
            "<b>Java 17+</b> y <b>Spring Boot</b>. SQL a nivel productivo. Infraestructura "
            "<b>AWS</b> (EKS, Lambda, RDS, S3, ECR, ElastiCache, Secrets Manager, KMS) con "
            "<b>CloudFormation</b>; Terraform operativo. Kubernetes: Deployment, ConfigMap, HPA; "
            "familiaridad con VirtualService en plataformas con mesh.",
            styles["CVBody"],
        )
    )

    story.append(Paragraph("Competencias técnicas", styles["CVSection"]))
    story.append(
        bullet_list(
            [
                "Lenguajes: Python, Java, JavaScript, PHP, SQL",
                "Backend: Django, Flask, Celery, Spring Boot, Spring Web, Spring Data JPA, APIs REST",
                "AWS: EKS, ECR, Lambda, S3, RDS, ElastiCache, Secrets Manager, KMS",
                "IaC / despliegue: CloudFormation (avanzado), Terraform (básico), Kubernetes",
                "Prácticas: Git, CI/CD, pruebas unitarias e integración",
            ],
            styles["CVBody"],
        )
    )
    story.append(Spacer(1, 6))

    story.append(Paragraph("Experiencia profesional", styles["CVSection"]))
    story.append(
        Paragraph(
            "Desarrollador de Software &nbsp;|&nbsp; [Empresa] &nbsp;|&nbsp; [Ciudad] &nbsp;|&nbsp; [Año] – Actualidad",
            styles["CVJobHead"],
        )
    )
    story.append(Paragraph("Sector: banca / fintech", styles["CVJobSub"]))
    story.append(
        bullet_list(
            [
                "Microservicios en Python (Django/Flask) y Java/Spring Boot.",
                "APIs REST, RDS y tareas asíncronas con Celery.",
                "AWS: ECR, EKS, CloudFormation, Secrets Manager, KMS.",
                "Kubernetes: Deployments, ConfigMaps, HPA, VirtualService (lineamientos de plataforma).",
                "SQL y ElastiCache/Redis según arquitectura.",
                "Colaboración en curso en Bin-Stash (OSS): caché Spring Boot; PR en revisión.",
            ],
            styles["CVBody"],
        )
    )
    story.append(Spacer(1, 4))
    story.append(
        Paragraph(
            "Desarrollador &nbsp;|&nbsp; [Empresa anterior] &nbsp;|&nbsp; [fechas]",
            styles["CVJobHead"],
        )
    )
    story.append(
        bullet_list(
            [
                "Desarrollo en PHP (~1,5 años) y JavaScript (~2 años) según etapa del proyecto.",
            ],
            styles["CVBody"],
        )
    )

    story.append(Paragraph("Formación", styles["CVSection"]))
    story.append(Paragraph("[Título / institución / año]", styles["CVBody"]))
    story.append(
        Paragraph(
            "Formación interna en Spring Boot y microservicios (organización).",
            styles["CVBody"],
        )
    )

    doc = SimpleDocTemplate(
        str(OUT),
        pagesize=letter,
        rightMargin=0.75 * inch,
        leftMargin=0.75 * inch,
        topMargin=0.75 * inch,
        bottomMargin=0.75 * inch,
    )
    doc.build(story)
    print(f"PDF generado: {OUT}")


if __name__ == "__main__":
    main()