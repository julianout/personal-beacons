# Personal Beacons

Personal Beacons ajoute à Minecraft une balise personnelle multibloc à six paliers. Assemblez-la, branchez une source de Forge Energy (FE), puis choisissez ses effets en installant des blocs modificateurs. Une balise active suit son propriétaire à travers les dimensions tant que les tronçons de la structure sont chargés.

## Installation

- Utiliser **Minecraft Java 1.21.1**, **NeoForge 21.1** et **Java 21**. Le mod a été compilé et vérifié avec NeoForge **21.1.268**.
- Télécharger le JAR depuis [Releases](../../releases) ou le compiler avec la commande ci-dessous. Copier le JAR dans le dossier `mods` du profil NeoForge. Retirer le JAR de la version précédente. En multijoueur, utiliser la même version sur le serveur et sur les clients.
- Pour alimenter la machine, fournir du FE avec un générateur et un câble compatibles du modpack. L’entrée du contrôleur accepte les six faces.

La version 1.3.7 utilise l’identifiant `personalbeacons`. Démarrer un nouveau monde pour cette édition et conserver les anciens mondes avec leur version d’origine. Adapter les recettes, tags et scripts du modpack au nouvel espace de noms.

## Construire la première balise

1. Fabriquer un cœur de balise à partir d’une balise vanilla, puis le contrôleur personnel T1. Les recettes sont dans le livre de recettes de Minecraft.
2. Poser le contrôleur. Le joueur qui le pose en devient propriétaire. Laisser de la place sur **5 × 5 blocs** horizontalement et **deux blocs sous le contrôleur**.
3. Préparer **20 cadres T1 ou supérieurs**, **12 panneaux** et **4 modificateurs**. Les panneaux opaques et transparents sont interchangeables. Les modificateurs neutres remplissent les emplacements disponibles.
4. Tenir l’assembleur en main principale. Faire un clic gauche sur le contrôleur pour voir les pièces manquantes et l’aperçu. Faire des clics droits pour poser les blocs depuis l’inventaire. Les pièces peuvent aussi être posées manuellement aux positions du plan.
5. Connecter le FE et installer au moins un modificateur actif. Avec un seul module actif, la consommation initiale est de **576 FE/t**. La redstone reçue par le contrôleur met la balise en veille.

Un clic droit sur le contrôleur ouvre l’interface de la balise avec la main principale vide ou un bloc en main. S’accroupir permet de poser le bloc contre le contrôleur. Maj + clic droit avec l’assembleur retire le bloc ciblé en survie. En créatif, la même action sur le contrôleur retire les composants de la structure formée. Le clic droit simple en créatif remplit les emplacements libres avec les pièces par défaut.

Si l’alimentation ou la structure s’interrompt, les potions déjà reçues expirent naturellement. Le vol accordé par Personal Beacons disparaît dès que la dernière source de ce vol s’arrête.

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

## Interface 3D

Glisser dans la vue pour tourner, utiliser la molette pour zoomer et glisser avec le clic droit pour décaler la caméra. Le bouton **Recentrer** rétablit la vue de départ.

Déposer un modificateur dans la case dédiée, ou faire Maj + clic dessus depuis l’inventaire. La balise le place automatiquement dans une case disponible. Cliquer sur **Retirer** pour récupérer un module. Si l’installation avait remplacé un bloc neutre, la balise remet ce bloc. Pour un module installé à la main, elle prend un neutre compatible de l’inventaire s’il y en a un. Sinon, le retrait demande confirmation et laisse une case vide.

## Modules à déclenchement

| Module | Palier par défaut | Utilisation | FE par déclenchement |
| --- | --- | --- | ---: |
| Amortisseur | T1 | Automatique dès qu’une chute inflige des dégâts. Réduit ces dégâts de 75 %. | 1 500 |
| Aimant filtrant | T2 | Attire les objets autorisés à portée et en vue. S’accroupir le suspend. | 300 par objet attiré |
| Purge | T3 | Retire un effet négatif autorisé. Recharge de 10 s. | 5 000 |
| Propulseur d’élytre | T4 | Assigner **Poussée de balise** dans les commandes et presser la touche en vol plané. Recharge de 3 s. | 8 000 |
| Blindage adaptatif | T5 | Réduit de moitié un coup d’au moins trois cœurs après l’armure. Recharge de 10 s. | 12 000 |
| Rappel d’urgence | T6 | Avec le terminal lié, s’accroupir et maintenir le clic droit en l’air 2 s. Recharge de 60 s. | 75 000 |

Le contrôleur utilise aussi son coût de fonctionnement habituel. Le coût par action, la recharge, le palier minimal, la portée de l’aimant, la liste de Purge et les dimensions accessibles au rappel se règlent côté serveur. Les dimensions différentes sont bloquées pour le rappel par défaut.

Le diagnostic du contrôleur indique les modules installés qui demandent un palier supérieur.

## Terminal, zone et évolution

1. Utiliser le terminal sur ton propre contrôleur pour le lier. Un clic droit en l’air affiche le diagnostic et des boutons dans le chat. Ouvrir le chat pour cliquer, en gardant le terminal en main.
2. Pour régler l’aimant, cliquer sur **Ajouter au filtre** et saisir un identifiant comme `minecraft:iron_ingot`. Un filtre vide accepte tous les objets éligibles. Un datapack ou KubeJS peut exclure des objets avec le tag `personalbeacons:magnet_ignored`.
3. Pour le rappel, se tenir à moins de 16 blocs du contrôleur sur un sol sûr avec deux blocs d’air au-dessus, puis cliquer sur **Enregistrer ici**. Le contrôleur et le point doivent rester chargés.
4. Pour partager des effets, basculer le contrôleur en mode **de zone**, ajouter les invités par leur nom puis cliquer sur les effets de potion à partager. Les joueurs autorisés les reçoivent dans le rayon de la balise. Les effets liés au vol et les actions personnelles restent réservés au mode personnel.
5. Pour préparer une amélioration, choisir le palier dans le terminal, puis faire un clic gauche sur le contrôleur avec l’assembleur. Le bleu marque les cases libres à remplir, l’orange les cadres à remplacer et le rouge les positions bloquées. Le palier choisi sert à l’aperçu. Le clic droit continue d’assembler la structure correspondant au contrôleur posé.

Les commandes du terminal sont regroupées sous `/personalbeacons`.

## Développement

Installer un JDK 21 et vérifier que `java -version` l’utilise. Le wrapper Gradle est fourni.

```powershell
.\gradlew.bat build
```

Le résultat est `build/libs/personal-beacons-1.3.7.jar`. Utiliser `./gradlew build` sous Linux ou macOS. Pour lancer un client de développement, utiliser la tâche `runClient`.

- Les plans sont dans [structures.json](donnees-balise-personnelle/structures.json) et sont intégrés au JAR par Gradle.
- Les recettes et les tables de butin sont dans [les données du mod](src/main/resources/data).
- Les modèles et textures originaux sont dans [les ressources graphiques](src/main/resources/assets/personalbeacons). Le [générateur de pixel art](tools/generate_art.py) permet de les reproduire avec Python et Pillow.
- Les réglages de serveur, dont la réserve et le coût par modificateur, sont dans `serverconfig/personalbeacons-server.toml` du monde.

## KubeJS et Spatial Ascension

Personal Beacons fonctionne avec KubeJS ou seul. Les recettes emploient le namespace `personalbeacons`, par exemple `personalbeacons:controller_1`, `personalbeacons:assembler` et `personalbeacons:modifier_creative_flight`. Utiliser `ServerEvents.recipes` pour les modifier. Conserver l’identifiant d’une recette remplacée pour que le déblocage vanilla continue de la cibler.

Toutes les recettes de Personal Beacons sont personnalisables avec un datapack ou KubeJS. Cet exemple remplace le mica par un éclat d’améthyste dans la recette du contrôleur T1 en conservant son identifiant. Enregistrer le script dans `kubejs/server_scripts/personal_beacons_recipes.js`.

```js
ServerEvents.recipes(event => {
  event.replaceInput(
    { id: 'personalbeacons:controller_1' },
    'personalbeacons:mica',
    'minecraft:amethyst_shard'
  )
})
```

Les structures acceptent les blocs déclarés dans `personalbeacons:panels`, `personalbeacons:frames/tier_1` à `tier_6` et `personalbeacons:modifiers/<effet>`. Un bloc ajouté à `personalbeacons:frames/tier_3` convient aux structures T1, T2 et T3. Les effets reprennent les suffixes des blocs `modifier_*`, par exemple `speed`, `null` et `creative_flight`. Un bloc affecté à deux effets est refusé. Utiliser des blocs sans entité de bloc ni fluide. La validation reprend les tags après `/reload`.

```js
ServerEvents.tags('block', event => {
  event.add('personalbeacons:panels', 'minecraft:polished_deepslate')
})
```

Pour **Spatial Ascension 0.5.7**, retirer les anciens scripts d’intégration de la balise et copier le contenu du [dossier KubeJS fourni](integrations/spatial-ascension/kubejs) dans le dossier `kubejs` du profil. La recette du cœur utilise le circuit industriel du pack et se débloque en obtenant ce circuit. Les contrôleurs T1 à T6 suivent les protocoles P2 à P7. Le vol requiert l’unité gravitationnelle de Mekanism et le processeur spatial. Replication exclut les objets de Personal Beacons. Pour l’énergie, utiliser le FE du pack via Powah ou Mekanism. Placer les structures dans des chunks qui restent chargés si les effets doivent suivre le joueur à distance.

Les nouveaux modules utilisent les six mêmes étapes de progression, et le terminal utilise le circuit industriel. Les recettes restent modifiables depuis KubeJS en conservant leurs identifiants.

## Historique et droits

Voir le [journal des versions](CHANGELOG.md). Le concept des balises personnelles est inspiré d’Environmental Tech. Les modèles et textures ont été créés pour Personal Beacons. Les métadonnées du mod déclarent « All Rights Reserved ».
