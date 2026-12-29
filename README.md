# BrushPainter

Plugin autonome pour **Paper 1.21.11**, compilé avec **Java 21**.

## Fonctionnalités

### Peinture des blocs
- Le pinceau doit être en main principale.
- Le colorant vanilla doit être en seconde main.
- Clic droit sur un bloc compatible pour appliquer la couleur.
- Les colorants sont consommés uniquement lorsqu'un bloc change réellement de couleur.
- Le pinceau perd un point de durabilité uniquement lorsqu'une peinture réussit.
- Les particules utilisent la couleur du colorant.
- Les propriétés de bloc compatibles sont conservées (orientation, partie de lit, etc.).
- Les boîtes de Shulker conservent leur contenu, leur nom et leur verrou.
- Les bannières avec motifs sont refusées.

Familles prises en charge : laine, béton, poudre de béton, terre cuite, terre cuite émaillée, verre, vitres, verre teinté coloré, tapis, boîtes de Shulker, bougies, lits et bannières.

### Tableaux
- Clic droit avec le pinceau : tableau suivant.
- Sneak + clic droit : tableau précédent.
- Seuls les tableaux de mêmes dimensions sont proposés.
- Les tableaux ne consomment ni colorant ni durabilité.
- Des particules apparaissent après un changement réussi.

### Apparence du pinceau
- Son nom devient « Pinceau [Couleur] », en gras et dans la couleur du colorant.
- Son modèle est sélectionné selon le colorant tenu en seconde main.
- L'apparence temporaire est restaurée lorsque le pinceau n'est plus tenu en main principale ou lorsque le colorant est retiré.
- Le changement de modèle nécessite le resource pack BrushPainter.

## Compilation

Prérequis : JDK 21 et Maven.

```bash
mvn clean verify
```

Le JAR est généré dans `target/BrushPainter-1.0.0-SNAPSHOT.jar`.

## Installation

1. Copier le JAR dans le dossier `plugins/`.
2. Démarrer le serveur Paper 1.21.11.
3. Ajuster `plugins/BrushPainter/config.yml`.
4. Télécharger le resource pack depuis la branche [resource-pack](https://github.com/ElouanLJ/BrushPainter/archive/refs/heads/resource-pack.zip), puis installer le ZIP dans le dossier `resourcepacks/` du client.

## Configuration

- `painting.enabled` : active/désactive le changement des tableaux.
- `painting.particles.*` : règle les particules des tableaux.
- `blocks.enabled` : active/désactive la peinture des blocs.
- `blocks.consume-dye` : consomme un colorant par bloc modifié.
- `blocks.damage-brush` : use le pinceau d'un point par bloc modifié.
- `blocks.particles.*` : règle les particules des blocs.
- `brush.dynamic-name` : active le nom coloré.
- `brush.dynamic-model` : active le modèle coloré (resource pack requis).

## Resource pack

Le resource pack est fourni dans la branche [`resource-pack`](https://github.com/ElouanLJ/BrushPainter/tree/resource-pack). Il contient les 16 modèles, leurs définitions et leurs textures PNG. Le pack doit être distribué aux joueurs séparément du plugin.