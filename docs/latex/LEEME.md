# Documentos en LaTeX

`comun` tiene el formato y los datos de la portada, iguales a los de los demás entregables. Los nombres del tutor laboral y de la tutora de prácticas se completan en `comun/datos.tex` solo en la copia que se entrega. Para generar el PDF de DIS-03 se necesita MiKTeX o TeX Live:

```powershell
cd docs\latex\DIS-03
latexmk -pdf -interaction=nonstopmode -halt-on-error -outdir=../../../tmp/latex DIS-03_Arquitectura_v2.0.tex
copy ..\..\..\tmp\latex\DIS-03_Arquitectura_v2.0.pdf ..\..\
```
