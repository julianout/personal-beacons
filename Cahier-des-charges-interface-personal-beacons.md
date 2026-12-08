# Cahier des charges · Interface 3D de Personal Beacons

**Cible** · Minecraft 1.21.1, NeoForge, Personal Beacons et Spatial Ascension.
**À valider** · Cette maquette sert à choisir l’interface avant le développement.

![Maquette de l’écran 3D de Personal Beacons](docs/interface/vue-3d-modules.png)

## Ce que voit le joueur

Un clic droit à main vide sur le contrôleur ouvre **un seul écran**. En haut figurent le palier, l’état de la balise et la réserve d’énergie. À gauche, une vue 3D présente la structure actuelle. À droite, un emplacement **Ajouter un modificateur** surplombe la liste des modules installés. L’inventaire Minecraft est accessible en bas.

### Vue 3D

- Glisser avec le clic gauche pour tourner autour de la balise. Utiliser la molette pour zoomer et le clic droit glissé pour décaler la vue. Un bouton recentre la caméra.
- Représenter les blocs réellement posés, y compris les modificateurs ajoutés à la main. Sur une structure incomplète, afficher les blocs manquants en transparence.
- Après une installation ou un retrait, actualiser la vue et faire ressortir brièvement la position modifiée. La vue sert à observer la structure. Les actions se font dans le panneau de droite.

### Ajouter ou retirer un modificateur

1. **Ajouter.** Déposer un modificateur de l’inventaire dans la case dédiée, ou faire Maj + clic dessus depuis l’inventaire. La balise l’installe automatiquement dans une case de modificateur libre ou utilisée par un bloc neutre. Un bloc actif déjà installé reste en place.
2. **Retirer.** Sur la ligne du module installé, cliquer sur **Retirer**. Un exemplaire revient dans l’inventaire. Si le module avait remplacé un bloc neutre, la balise remet ce bloc à sa place et conserve une structure complète.
3. **Voir l’état.** La liste affiche le nom, le nombre d’exemplaires et leur état. Un module posé manuellement sous le bon palier reste visible avec un message comme **T4 requis**. Une action refusée affiche son motif près de la case ou du bouton.

Exemple en jeu. Je glisse un **Propulseur d’élytre** dans une T4. Le module apparaît dans la liste et dans la vue 3D. Plus tard, je clique sur **Retirer** et je récupère mon propulseur.

## Règles à respecter

- Les changements touchent les blocs du multibloc dans le monde. Le stockage des blocs neutres retirés se fait dans le contrôleur, à raison d’un bloc par emplacement concerné. Sur les structures existantes, si aucun neutre n’est stocké pour un module, utiliser un neutre compatible de l’inventaire s’il y en a un. Sinon, indiquer que le retrait laissera une case vide et arrêtera la balise jusqu’à réparation.
- L’ajout et le retrait utilisent un exemplaire par action. Si l’ajout est refusé, l’objet reste avec le joueur. S’il manque de la place pour rendre un modificateur, le retrait est refusé. Un même bloc neutre ne peut être rendu et restauré qu’une seule fois. Préserver la réserve au redémarrage et définir sa restitution lors du démontage du contrôleur.
- Le serveur choisit une position éligible dans un ordre stable, en privilégiant une case vide avant un neutre. Il vérifie la portée, le propriétaire ou les droits d’édition, le palier configuré, les protections locales, le chargement du tronçon et le contenu réel de l’inventaire. Enchaîner la modification du bloc, de l’inventaire et de la réserve comme une seule opération. Une erreur ou une demande répétée ne doit créer ni perte ni doublon.
- Réutiliser les plans et les tags `personalbeacons:modifiers/<effet>` existants. Les modules compatibles ajoutés via KubeJS doivent être reconnus. Réafficher l’état réel après un échange ou un rechargement des tags. Respecter les restrictions des modes personnel et zone.
- Le clic droit avec l’assembleur ou le terminal conserve son comportement actuel. Le joueur continue d’utiliser l’assembleur pour les cadres, les panneaux et les changements de palier. Le menu ferme si le contrôleur disparaît ou si le joueur sort de portée.

## Direction artistique

Dessiner l’interface pour Personal Beacons, avec un fond graphite, des bordures métalliques sobres et des accents verts. Réutiliser les modèles et les textures de blocs que le jeu charge pour le rendu de la structure. Le repère fonctionnel côté gestion des modules est le flux de dépôt et de retrait décrit ci-dessus. L’apparence, la disposition et les ressources graphiques sont propres à Personal Beacons.

## Vérification avant livraison

| Essai | Résultat |
| --- | --- |
| Ouvrir chacune des six balises | Le plan correspond au palier. Rotation, zoom et recentrage fonctionnent, y compris sur une T6. |
| Déposer un propulseur sur une T4, puis le retirer | Le bloc apparaît dans le monde et la liste. Au retrait, l’objet revient et le neutre réapparaît. |
| Déposer le propulseur sur une T1 | Le jeu indique **T4 requis** et le joueur conserve l’objet. |
| Retirer un module placé à la main | Le neutre disponible est utilisé. À défaut, l’écran signale la case vide et l’état incomplet. |
| Inventaire plein, visiteur sans droits, chunk déchargé ou double clic | Les actions non valides sont refusées sans perte, doublon ni changement de structure. |
| Sauvegarder et relancer, puis tester le pack | La réserve et les modules sont conservés. Les tags KubeJS et le mode multijoueur fonctionnent. |
