# Addon d’exemple Personal Beacons

Cet addon enregistre un contrôleur **T7** et le **Courant prismatique**, un modificateur T7 qui applique la Grâce du dauphin et consomme 120 FE/t en plus du coût de base de la balise.

## Essayer l’addon

1. Construire les deux JAR avec `./gradlew build exampleAddonJar`. Sous Windows, utiliser `gradlew.bat build exampleAddonJar`. Le mod de base est produit dans `build/libs` et l’addon dans `build/examples`.
2. Mettre `personal-beacons-1.4.2.jar` et `personal-beacons-example-addon-1.0.0.jar` ensemble dans le dossier `mods` d’un profil Minecraft 1.21.1 avec NeoForge 21.1. Utiliser les mêmes mods sur le serveur et les clients.
3. En mode Créatif, prendre le contrôleur et le modificateur dans l’onglet des blocs fonctionnels.
4. Poser le contrôleur. Faire un clic droit avec l’assembleur en Créatif pour construire le plan. Il utilise quatre blocs d’améthyste, trois blocs de verre teinté et deux modificateurs neutres.
5. Alimenter le contrôleur en FE, puis installer le Courant prismatique depuis l’inventaire du menu.

Le code complet de l’addon est dans [PrismaticAddon.java](src/main/java/fr/modpack/personalbeacons/example/PrismaticAddon.java).

## Développer un addon

Dans un projet NeoForge ModDevGradle, mettre le JAR de Personal Beacons dans `libs/` et ajouter `implementation files('libs/personal-beacons-1.4.2.jar')` aux dépendances Gradle. Déclarer également `personalbeacons` comme dépendance obligatoire des deux côtés dans `neoforge.mods.toml`, comme dans [l’exemple](src/main/resources/META-INF/neoforge.mods.toml).

- Appeler `BeaconApi.registerModifier` et `BeaconApi.registerTier` dans le constructeur du mod. Les fournisseurs de blocs et d’effets peuvent pointer vers des objets enregistrés via `DeferredRegister`.
- Un `ModifierDefinition` reçoit un identifiant dans l’espace de noms de l’addon, le bloc et un `Holder<MobEffect>` fournis à la demande, le tier minimum, le coût en FE/t par bloc, la couleur RGB et un `Component` de lore. Le nom vient du `BlockItem`. Utiliser un composant traduit et fournir les ressources de langue de l’addon.
- Un `TierDefinition` reçoit un entier unique supérieur à 6, un `ControllerBlock` du même tier, les blocs de cadre et de panneau, la liste des cases et une couleur RGB de faisceau. L’addon enregistre le contrôleur et son objet. Personal Beacons fournit le menu, la réserve de FE et le fonctionnement de la balise.
- Chaque `Cell` associe un décalage par rapport au contrôleur à un rôle `FRAME`, `PANEL` ou `MODIFIER`. Les décalages vont de −31 à +31 sur chaque axe. Un plan contient de 1 à 4 096 positions distinctes. Les cadres et panneaux du tier utilisent les blocs fournis. Les cases de modificateur acceptent les blocs reconnus par Personal Beacons.
- Donner un `BlockItem` standard aux blocs utilisés par l’assembleur et le menu. Employer des blocs sans entité de bloc ni fluide pour les cadres, panneaux et modificateurs.

Pour les mondes déjà utilisés par un addon, conserver ses identifiants de blocs et son numéro de tier. Les plans et identifiants des six tiers intégrés restent ceux de Personal Beacons.
