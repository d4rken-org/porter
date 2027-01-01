---
title: Exemples de configuration
lang: fr
translation_key: setup-examples
language_name: Français
description: Des exemples pas à pas qui combinent les réglages de démarrage de Porter selon des objectifs courants.
---
# Exemples de configuration
{: #setup-examples }

Chaque configuration ci-dessous part d’un Porter fonctionnel : installé et démarré une fois avec succès. Si ce n’est pas encore fait, suivez d’abord [Installer et démarrer Porter](/setup). Les démarrages automatiques ne fonctionnent que dans l’utilisateur principal de l’appareil. Ils utilisent root si vous avez démarré Porter avec root la dernière fois. Sinon, à moins que l’appareil ne soit déjà configuré pour utiliser ADB sur un port TCP, Porter doit être [associé par débogage sans fil](/setup#wireless-debugging), même si vous le démarrez habituellement depuis un ordinateur.

| Je veux que Porter… | Configuration |
| --- | --- |
| fonctionne en permanence, y compris après un redémarrage | [Toujours actif](#always-running) |
| revienne quand je suis loin du Wi-Fi | [Redémarrages sans Wi-Fi](#restarts-without-wi-fi) |
| ne fonctionne que lorsqu’une application ou une automatisation en a besoin | [Démarrage à la demande](#started-on-demand) |
| laisse le moins d’accès de débogage ouvert possible | [Débogage désactivé quand il n’est pas utile](#debugging-off-when-not-needed) |
| démarre après un redémarrage sans aucun Wi-Fi | [Pas de Wi-Fi après un redémarrage](#no-wi-fi-after-a-restart) |

## Toujours actif
{: #always-running }

Porter démarre après le redémarrage de l’appareil et se relance s’il s’arrête de façon inattendue.

Compatible avec : root, ou débogage sans fil sur Android 11 ou ultérieur (Android TV : 13 ou ultérieur) avec le Wi-Fi après un redémarrage. Les Android TV plus anciens peuvent aussi utiliser cette configuration s’ils acceptent déjà ADB en TCP.

1. Dans **Paramètres**, **Démarrage**, activez **Lancer au démarrage** et **Chien de garde**. Si vous utilisez **Garder ADB via TCP jusqu’au redémarrage**, ouvrez **État et détails** de cette option et vérifiez que **Arrêter Porter après un lancement au démarrage** est désactivé.
2. Si Porter affiche **Fonctionnement en arrière-plan** ou **Alertes en arrière-plan** dans **Paramètres**, **Démarrage**, touchez l’élément et suivez les étapes. Sans ces étapes, Android peut arrêter Porter en arrière-plan, et Porter ne peut pas vous prévenir lorsqu’un démarrage échoue.
3. Sans root, si Porter risque de rester plus de 7 jours sans démarrer, activez **Disable adb authorization timeout** dans les options pour les développeurs ; sinon, Android oublie l’association. Cela maintient aussi l’autorisation de tous les ordinateurs et applications autorisés auparavant, même s’ils ne sont pas utilisés. [En savoir plus sur l’expiration des autorisations](/setup#authorization-timeout).

Sans root, les démarrages automatiques nécessitent le Wi-Fi, sauf si ADB est déjà configuré pour utiliser un port TCP. Pour le débogage sans fil, Porter attend un réseau qu’Android considère comme non facturé à l’usage. Sur Android 11 et 12, Android vous demande d’autoriser à nouveau le réseau Wi-Fi après chaque redémarrage ; touchez **Autoriser** lorsque la demande apparaît. Pour pouvoir aussi relancer Porter dans la journée sans Wi-Fi, ajoutez [Redémarrages sans Wi-Fi](#restarts-without-wi-fi).

## Redémarrages sans Wi-Fi
{: #restarts-without-wi-fi }

Après chaque redémarrage, démarrez Porter une fois par le débogage sans fil avec le Wi-Fi. Porter tente alors de basculer ADB en TCP. Une fois la bascule réussie, le chien de garde et les applications d’automatisation peuvent relancer Porter sans aucun réseau jusqu’au prochain redémarrage.

Compatible avec : Android 11 ou ultérieur ; sur Android TV, Android 13 ou ultérieur.

1. Dans **Paramètres**, **Démarrage**, activez **Garder ADB via TCP jusqu’au redémarrage** et confirmez.
2. Facultatif : avant de démarrer Porter, ouvrez **État et détails** et choisissez **Aléatoire** sous **Port**. Chaque bascule choisit alors un nouveau port, que les scanners réseau ont moins de chances de trouver. Modifier ce choix ne déplace pas un port déjà ouvert.
3. Après avoir activé l’option, démarrez Porter par le débogage sans fil. Si Porter est déjà en cours d’exécution et qu’ADB n’est pas encore en TCP, arrêtez Porter et démarrez-le à nouveau. Après chaque redémarrage de l’appareil, faites-le vous-même ou laissez **Lancer au démarrage** s’en charger. Un démarrage depuis un ordinateur ou avec root ne bascule pas ADB en TCP.
4. Ouvrez **État et détails** et vérifiez qu’ADB est configuré pour utiliser un port TCP. Porter ne fait pas la bascule tant que le service Shizuku d’origine est en cours d’exécution et a été lancé via ADB.

Jusqu’au prochain redémarrage, ADB reste configuré pour utiliser ce port. Tant que le débogage USB est activé, ADB y accepte les connexions depuis tous les réseaux que rejoint l’appareil, sans chiffrement, même lorsque Porter est arrêté. Avec **Désactiver le débogage USB à l’arrêt**, Porter tente de désactiver le débogage USB lorsque vous l’arrêtez. Le port se ferme lorsque le débogage USB est désactivé et se rouvre lorsque le débogage USB est réactivé. Les ordinateurs que vous n’avez pas autorisés auparavant doivent toujours être approuvés sur l’appareil. Chaque bascule redémarre ADB, ce qui déconnecte les ordinateurs et arrête tout autre élément lancé via ADB. N’utilisez cette option que si vous faites confiance aux réseaux que vous rejoignez. Pour supprimer la configuration TCP avant le prochain redémarrage, désactivez **Garder ADB via TCP jusqu’au redémarrage** et choisissez **Fermer maintenant**. Cela redémarre ADB, ce qui arrête Porter et tout autre élément lancé via ADB. Vérifiez que Porter indique que le port est fermé. Si Porter ne peut pas joindre ADB parce que le débogage USB est désactivé, activez le débogage USB et réessayez, ou redémarrez l’appareil. Réactiver le débogage USB rouvre temporairement le port. [En savoir plus sur le maintien d’ADB en TCP](/setup#keep-adb-on-tcp-until-reboot).

## Démarrage à la demande
{: #started-on-demand }

Une application d’automatisation ou une application qui le prend en charge démarre le service Porter lorsqu’elle a besoin d’un accès ADB, puis l’arrête. Une fois ADB en TCP, cela fonctionne aussi sans Wi-Fi.

Compatible avec : Android 11 ou ultérieur avec le Wi-Fi au démarrage de l’appareil ; sur Android TV, Android 13 ou ultérieur.

1. Configurez [Redémarrages sans Wi-Fi](#restarts-without-wi-fi) avec **Lancer au démarrage** activé. Vous pouvez laisser **Chien de garde** désactivé.
2. Dans **Garder ADB via TCP jusqu’au redémarrage**, **État et détails**, activez **Arrêter Porter après un lancement au démarrage**.
3. Ouvrez **Paramètres**, **Contrôler Porter avec des applications d’automatisation** et saisissez le jeton dans votre application d’automatisation ou dans l’application qui démarre Porter. [Détails du broadcast](/setup#start-and-stop-from-other-apps).
4. Facultatif : dans **Paramètres**, **Démarrage**, activez **Désactiver le débogage USB à l’arrêt**. Lorsqu’une application arrête Porter ou que Porter s’arrête de lui-même après un lancement au démarrage, Porter tente de désactiver le débogage USB. Cela ferme le port TCP jusqu’à ce que le débogage USB soit réactivé. Cela déconnecte aussi les ordinateurs et applications qui utilisent ADB et arrête tout autre élément lancé via ADB.

Après un redémarrage, Porter démarre automatiquement et s’arrête de nouveau si ce démarrage est passé par ADB en TCP. Il continue de fonctionner s’il a plutôt démarré par le débogage sans fil, ou si une application d’automatisation lui a déjà demandé de démarrer. Sans l’étape 4, arrêter Porter ne ferme pas le port TCP ; il reste ouvert jusqu’au prochain redémarrage, sauf si vous le fermez avant. Avec l’étape 4, un démarrage sans root réactive le débogage USB si Porter peut encore modifier ce réglage. Sinon, activez-le dans les options pour les développeurs et démarrez Porter une fois vous-même. Toute application qui connaît le jeton peut démarrer et arrêter Porter : ne le saisissez que dans des applications de confiance.

## Débogage désactivé quand il n’est pas utile
{: #debugging-off-when-not-needed }

Porter désactive le débogage sans fil après avoir démarré par son intermédiaire et tente de désactiver le débogage USB lorsque vous arrêtez Porter. Activer ces options ne modifie pas un Porter en cours d’exécution ; elles s’appliquent à partir du prochain démarrage ou arrêt.

Compatible avec : Android 11 ou ultérieur ; sur Android TV, Android 13 ou ultérieur. L’étape 2 fonctionne aussi sur les téléphones plus anciens.

1. Dans **Paramètres**, **Démarrage**, activez **Désactiver le débogage sans fil**.
2. Activez **Désactiver le débogage USB à l’arrêt**. Cette option agit lorsque vous arrêtez Porter, lorsqu’une application d’automatisation l’arrête et lorsque Porter s’arrête de lui-même après un lancement au démarrage, mais seulement si Porter a été démarré via ADB. Elle laisse le débogage USB inchangé après un démarrage avec root. Elle laisse aussi le débogage USB activé tant que le service Shizuku d’origine lancé via ADB est en cours d’exécution, si Porter ne peut pas vérifier ce qui s’exécute via ADB, ou si un autre démarrage est déjà en attente.
3. Facultatif : configurez aussi [Redémarrages sans Wi-Fi](#restarts-without-wi-fi). Une fois que Porter a basculé ADB en TCP, les démarrages suivants peuvent utiliser ce port sans réactiver le débogage sans fil. Jusqu’au prochain redémarrage, ADB écoute sur ce port, sans chiffrement, sur tous les réseaux que rejoint l’appareil tant que le débogage USB est activé. Lorsque l’étape 2 désactive le débogage USB, le port se ferme jusqu’à ce que le débogage USB soit réactivé. Si Android demande à nouveau d’autoriser le débogage sans fil sur ce réseau une fois que Porter fonctionne en TCP, touchez **Annuler** ; Porter continue de fonctionner.

Désactiver le débogage sans fil déconnecte les ordinateurs et applications qui l’utilisent. Désactiver le débogage USB déconnecte les ordinateurs et applications qui utilisent ADB et arrête tout ce qui a été lancé via ADB. Sans root, **Lancer au démarrage**, le chien de garde et les démarrages par automatisation peuvent réactiver le débogage USB. Si ADB n’est pas déjà configuré pour utiliser un port TCP, ils peuvent aussi réactiver le débogage sans fil. Android peut alors vous demander d’autoriser à nouveau le réseau. Le débogage USB reste activé tant que Porter fonctionne via l’accès par débogage, car Porter en a besoin.

Pour garder le débogage complètement désactivé, désactivez **Lancer au démarrage** et **Chien de garde**, désactivez les automatisations qui démarrent Porter et arrêtez Porter. Si le débogage est encore activé ensuite, par exemple sans l’étape 2 ou après un démarrage avec root, désactivez-le dans les options pour les développeurs. [En savoir plus sur les paramètres de débogage](/setup#keep-debugging-off).

## Pas de Wi-Fi après un redémarrage
{: #no-wi-fi-after-a-restart }

Avec root, Porter démarre après un redémarrage sans attendre le Wi-Fi : démarrez Porter une fois avec root, puis activez **Lancer au démarrage**.

Sans root, le démarrage automatique nécessite le Wi-Fi après un redémarrage, sauf si l’appareil accepte déjà ADB sur un port TCP. Android ferme le port temporaire ouvert par **Garder ADB via TCP jusqu’au redémarrage** lorsque l’appareil redémarre. Vous pouvez toujours démarrer Porter manuellement depuis un ordinateur en USB, sans Wi-Fi ; voir [Avec un ordinateur](/setup#with-a-computer).
