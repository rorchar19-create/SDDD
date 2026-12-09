# Mes Carrés

Une appli Android de pages de mini-navigateurs, entièrement personnalisable.

## Ce que tu peux faire
- Créer autant de pages que tu veux (bouton « + Page » en haut) : Resto, Perso, Musique…
- Choisir 1 à 6 carrés par page (bouton « Réglages »).
- Chaque carré est un vrai navigateur : tape une adresse ou une recherche Google dans sa barre.
- ⤢ agrandit le carré en plein écran, appuie encore pour revenir à tous les carrés.
- En plein écran, ◀ et ▶ passent au carré précédent ou suivant.
- ⋯ ouvre le menu du carré : retour, recharger, zoom de la page (de 25 % à 250 %, gardé pour ce carré), et réglages (nom, couleur, page de départ).
- Tu peux aussi zoomer avec deux doigts.
- Tu te connectes une fois dans un carré : la connexion est gardée.
- Chaque carré rouvre la dernière page que tu y as laissée.
- « Réglages » > « Ajouter cette page sur l'écran d'accueil » : chaque page peut avoir sa propre icône, comme une appli à part.
- Appui long sur le nom d'une page pour la régler ou la supprimer.

## Nouveau dans la V2
- Look futuriste : fond sombre, carrés à bord néon, horloge en haut à droite.
- 5 thèmes au choix (bouton ✦) : Néon cyan, Magenta, Matrix, Or, Glace.
- Sites sauvés : dans le menu ⋯ d'un carré, « ★ Sauver ce site », puis « ☆ Mes sites » pour l'ouvrir dans n'importe quel carré.
- Actualisation automatique par carré : jamais, 1, 5 ou 15 minutes (parfait pour suivre tes chiffres).
- Sauvegarde : bouton ✦ > « Copier toute ma config », colle-la dans une note ; « Restaurer » pour la retrouver sur un autre téléphone.
- Léger : aucune bibliothèque en plus, marche dès Android 7 (téléphones de 2016). Les pages cachées se mettent en pause pour économiser la batterie.

## Fabriquer l'appli avec GitHub (gratuit)
1. Décompresse le zip.
2. Crée un compte sur github.com, puis un nouveau dépôt (bouton « New »), nomme-le MesCarres.
3. Clique « uploading an existing file » et glisse TOUT le contenu du dossier CarresResto (y compris le dossier .github).
4. Va dans l'onglet « Actions » : la fabrication démarre toute seule (3 à 5 minutes).
5. Quand c'est vert, clique dessus, puis télécharge « Mes-Carres-APK » en bas de la page.
6. Sur ton téléphone, dézippe et ouvre app-debug.apk. Android te demandera d'autoriser l'installation depuis cette source : accepte.

Si l'onglet « Actions » ne démarre rien, le dossier caché .github n'a pas été envoyé.
Dans ton dépôt : « Add file » > « Create new file », nomme-le exactement .github/workflows/build.yml
et colle dedans le contenu du fichier build.yml de ce dossier.

## Nouvelle version
Remplace les fichiers dans ton dépôt GitHub : une nouvelle appli se fabrique toute seule.
Installe-la par-dessus l'ancienne, tes pages et connexions sont gardées.
