# Journal des versions

## 1.4.2

Minecraft Java 1.21.1 · NeoForge 21.1 · Java 21

- En mode zone, la balise coupe le faisceau et cesse de consommer des FE si aucun effet sélectionné n’est installé et autorisé. Elle redémarre quand un effet redevient disponible.
- La vision nocturne partagée se renouvelle avant le clignotement de fin d’effet. Elle peut persister jusqu’à 13 secondes après la sortie de zone. Les autres effets de zone gardent leur durée de 3 secondes.
- L’assembleur évite de placer des blocs sur les joueurs et les créatures qui occupent une case.
- Construire ou démonter une balise ne force plus les autres balises de la dimension à revérifier tous leurs composants.
- Le menu réutilise le plan et le surlignage blanc quand seule l’énergie change. Les changements d’inventaire et de structure actualisent les emplacements proposés.
- Quand le partage est désactivé sur le serveur, le bloc de partage ne se surligne plus et son installation est refusée par le menu et l’assembleur. Les blocs déjà placés restent récupérables.
- Le codec du contrôleur accepte les paliers d’addons supérieurs au T6. Le mod de base conserve ses six paliers.

Sur un serveur, installer la même version sur le serveur et les clients. Les balises T1 à T6 déjà placées sont conservées.

## 1.4.1

- Répartit les vérifications des structures entre les ticks serveur pour réduire les pics de charge quand de nombreuses balises se chargent ensemble.
- Réutilise les positions et les états des blocs déjà vérifiés lorsque la structure reste identique. Réduit les vérifications redondantes de l’appartenance des blocs et des modificateurs.
- Met en cache le coût en énergie des modificateurs. Invalide les résultats concernés quand les modules, les réglages ou les tags changent.
- Vérifie la présence des chunks de la structure sans créer de positions de bloc temporaires.

## 1.4.0

- Ajoute une couleur et une description française et anglaise aux modificateurs.
- Ajoute une API NeoForge pour enregistrer des modificateurs et des paliers depuis un addon.
- Conserve les structures, blocs et données des balises Personal Beacons T1 à T6.

## 1.3.7

- Renomme le mod Personal Beacons et utilise l’identifiant `personalbeacons` pour les blocs, les objets, les commandes, les recettes et les intégrations KubeJS.
- Ouvre l’interface au clic droit avec un bloc en main. Le clic droit accroupi permet toujours de poser le bloc.

## 1.3.6

- Place l’inventaire sous les modules et agrandit la vue 3D à gauche.
- Affiche la réserve de FE uniquement au survol de la jauge.

## 1.3.5

- Redessine l’interface des balises avec un cadre gris opaque, une disposition plus compacte et une jauge d’énergie verticale.

## 1.3.4

- Aligne les limites natives de l’interface avec le panneau affiché pour garder les éléments d’EMI en dehors de la vue 3D.

## 1.3.3

- Corrige l’orientation des faces des blocs dans l’aperçu 3D. Les faces extérieures restent visibles quand la caméra tourne autour de la structure.

## 1.3.2

- Corrige la profondeur et l’angle par défaut de la vue 3D pour que les blocs au premier plan masquent correctement ceux derrière eux.
- Dessine les panneaux transparents après les pièces opaques et garde l’éclairage de l’aperçu indépendant du monde.

## 1.3.1

- Adapte la disposition à l’échelle GUI et à la taille de fenêtre de Minecraft.
- Agrandit l’aperçu 3D et maintient la zone de dépôt et les boutons dans leurs panneaux.

## 1.3.0

- Ajoute une interface originale avec vue 3D de la structure, rotation, zoom et déplacement.
- Installe les modificateurs depuis l’inventaire, permet de les retirer et remet en place les blocs neutres remplacés.
- Affiche les modules installés, leurs restrictions de palier et les raisons de refus.

## 1.2.1

- Affiche dans le diagnostic les modules installés qui demandent un contrôleur de palier supérieur.

## 1.2.0

- Ajoute six modificateurs à déclenchement, de l’amortisseur au rappel d’urgence.
- Ajoute le terminal de liaison pour le diagnostic, le filtrage de l’aimant, le rappel et le partage des effets.
- Ajoute un mode de zone pour les invités autorisés et un aperçu d’assemblage vers un palier supérieur.
- Relie les nouvelles recettes aux étapes de progression de Spatial Ascension 0.5.7.

## 1.1.0

- Ajoute des tags de blocs pour adapter les cadres, panneaux et modificateurs avec des datapacks ou KubeJS.
- Revalide les structures après un rechargement des tags.
- Fournit une intégration KubeJS pour Spatial Ascension 0.5.7 avec une progression des recettes alignée sur les protocoles du pack et des exclusions pour Replication.
- Inclut les six paliers de balises, l’assembleur avec aperçu, les modificateurs et les modèles et textures de Personal Beacons.
