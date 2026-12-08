# Aura Relay

Aura Relay ajoute à Minecraft une balise personnelle multibloc à six paliers. Assemblez-la, branchez une source de Forge Energy (FE), puis choisissez ses effets en installant des blocs modificateurs. Une balise active suit son propriétaire à travers les dimensions tant que les tronçons de la structure sont chargés.

## Installation

- Utiliser **Minecraft Java 1.21.1**, **NeoForge 21.1** et **Java 21**. Le mod a été compilé et vérifié avec NeoForge **21.1.268**.
- Télécharger le JAR depuis [Releases](../../releases) ou le compiler avec la commande ci-dessous. Copier `aura-relay-1.1.0.jar` dans le dossier `mods` du profil NeoForge. Si une version précédente d’Aura Relay est installée, retirer son JAR de ce dossier. En multijoueur, utiliser la même version sur le serveur et sur les clients.
- Pour alimenter la machine, fournir du FE avec un générateur et un câble compatibles du modpack. L’entrée du contrôleur accepte les six faces.

## Construire la première balise

1. Fabriquer un cœur de balise à partir d’une balise vanilla, puis le contrôleur personnel T1. Les recettes sont dans le livre de recettes de Minecraft.
2. Poser le contrôleur. Le joueur qui le pose en devient propriétaire. Laisser de la place sur **5 × 5 blocs** horizontalement et **deux blocs sous le contrôleur**.
3. Préparer **20 cadres T1 ou supérieurs**, **12 panneaux** et **4 modificateurs**. Les panneaux opaques et transparents sont interchangeables. Les modificateurs neutres remplissent les emplacements disponibles.
4. Tenir l’assembleur en main principale. Faire un clic gauche sur le contrôleur pour voir les pièces manquantes et l’aperçu. Faire des clics droits pour poser les blocs depuis l’inventaire. Les pièces peuvent aussi être posées manuellement aux positions du plan.
5. Connecter le FE et installer au moins un modificateur actif. Avec un seul module actif, la consommation initiale est de **576 FE/t**. La redstone reçue par le contrôleur met la balise en veille.

Un clic droit sur le contrôleur sans l’assembleur affiche le diagnostic. Maj + clic droit avec l’assembleur retire le bloc ciblé en survie. En créatif, la même action sur le contrôleur retire les composants de la structure formée. Le clic droit simple en créatif remplit les emplacements libres avec les pièces par défaut.

Si l’alimentation ou la structure s’interrompt, les potions déjà reçues expirent naturellement. Le vol accordé par Aura Relay disparaît dès que la dernière source de ce vol s’arrête.

## Pièces par palier

Chaque structure utilise un contrôleur de son palier. Les dimensions incluent le contrôleur et suivent l’ordre largeur × hauteur × profondeur.

| Palier | Dimensions | Cadres | Panneaux | Modificateurs |
| --- | --- | ---: | ---: | ---: |
| T1 | 5 × 3 × 5 | 20 | 12 | 4 |
| T2 | 7 × 4 × 7 | 36 | 24 | 8 |
| T3 | 9 × 5 × 9 | 56 | 40 | 12 |
| T4 | 11 × 6 × 11 | 80 | 60 | 16 |
| T5 | 13 × 7 × 13 | 108 | 84 | 20 |
| T6 | 15 × 8 × 15 | 140 | 112 | 24 |

## Développement

Installer un JDK 21 et vérifier que `java -version` l’utilise. Le wrapper Gradle est fourni.

```powershell
.\gradlew.bat build
```

Le résultat est `build/libs/aura-relay-1.1.0.jar`. Utiliser `./gradlew build` sous Linux ou macOS. Pour lancer un client de développement, utiliser la tâche `runClient`.

- Les plans sont dans [structures.json](donnees-balise-personnelle/structures.json) et sont intégrés au JAR par Gradle.
- Les recettes et les tables de butin sont dans [les données du mod](src/main/resources/data).
- Les modèles et textures originaux sont dans [les ressources graphiques](src/main/resources/assets/balisesperso). Le [générateur de pixel art](tools/generate_art.py) permet de les reproduire avec Python et Pillow.
- Les réglages de serveur, dont la réserve et le coût par modificateur, sont dans `serverconfig/balisesperso-server.toml` du monde.

## KubeJS et Spatial Ascension

Aura Relay fonctionne avec KubeJS ou seul. Les recettes emploient le namespace `balisesperso`, par exemple `balisesperso:controller_1`, `balisesperso:assembler` et `balisesperso:modifier_creative_flight`. Utiliser `ServerEvents.recipes` pour les modifier. Conserver l’identifiant d’une recette remplacée pour que le déblocage vanilla continue de la cibler.

Les structures acceptent les blocs déclarés dans `balisesperso:panels`, `balisesperso:frames/tier_1` à `tier_6` et `balisesperso:modifiers/<effet>`. Un bloc ajouté à `balisesperso:frames/tier_3` convient aux structures T1, T2 et T3. Les effets reprennent les suffixes des blocs `modifier_*`, par exemple `speed`, `null` et `creative_flight`. Un bloc affecté à deux effets est refusé. Utiliser des blocs sans entité de bloc ni fluide. La validation reprend les tags après `/reload`.

```js
ServerEvents.tags('block', event => {
  event.add('balisesperso:panels', 'minecraft:polished_deepslate')
})
```

Pour **Spatial Ascension 0.5.7**, fusionner le contenu de [son dossier KubeJS](integrations/spatial-ascension/kubejs) dans le dossier `kubejs` du profil. La recette du cœur utilise le circuit industriel du pack. Les contrôleurs T1 à T6 suivent les protocoles P2 à P7. Le vol requiert l’unité gravitationnelle de Mekanism et le processeur spatial. Replication exclut les objets d’Aura Relay. Pour l’énergie, utiliser le FE du pack via Powah ou Mekanism. Placer les structures dans des chunks qui restent chargés si les effets doivent suivre le joueur à distance.

## Historique et droits

Voir le [journal des versions](CHANGELOG.md). Le concept des balises personnelles est inspiré d’Environmental Tech. Les modèles et textures ont été créés pour Aura Relay. Les métadonnées du mod déclarent « All Rights Reserved ».
