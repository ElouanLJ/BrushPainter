# BrushPainter
Plugin autonome pour Paper 1.21.11, compilé avec Java 21.

## Fonctionnalités prévues
- Peindre les familles de blocs colorables avec les 16 colorants vanilla.
- Consommer un colorant et un point de durabilité par coloration réussie.
- Refuser les bannières qui possèdent des motifs.
- Afficher des particules DUST de la couleur appliquée.
- Modifier temporairement le nom et le modèle du pinceau selon le colorant en seconde main.
- Parcourir les tableaux de même taille : clic droit suivant, sneak + clic droit précédent, avec particules.

## Compilation
Lancer : mvn clean package
Le JAR sera généré dans target/.

## Installation
Placer le JAR dans plugins/, démarrer Paper 1.21.11, puis modifier plugins/BrushPainter/config.yml.

Le resource pack contenant les 16 variantes visuelles du pinceau sera ajouté séparément. Le changement de modèle nécessitera ce pack.