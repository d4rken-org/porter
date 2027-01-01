---
title: Dépannage
lang: fr
translation_key: troubleshooting
language_name: Français
description: Avec l’accès par débogage, il est normal de devoir relancer Porter après un redémarrage de l’appareil. Ouvrez Porter et utilisez votre mode de démarrage. L’association sans fil ne démarre pas à elle seule le service.
---
# Dépannage
{: #troubleshooting }

## Porter n’est pas en cours d’exécution
{: #porter-is-not-running }

Avec l’accès par débogage, il est normal de devoir relancer Porter après un redémarrage de l’appareil. Ouvrez Porter et utilisez votre [mode de démarrage](/setup). L’association sans fil ne démarre pas à elle seule le service.

## Le démarrage automatique ne fonctionne pas
{: #automatic-start-does-not-work }

Démarrez Porter manuellement une fois après l’installation avant de compter sur **Lancer au démarrage**. Un démarrage réussi par débogage accorde l’autorisation de paramètres Android nécessaire aux démarrages automatiques suivants. Si une notification mentionne `WRITE_SECURE_SETTINGS`, démarrez Porter avec un ordinateur, puis réessayez.

Le démarrage automatique dépend toujours de la disponibilité du débogage dans Android et de l’autorisation d’exécuter Porter en arrière-plan. Vérifiez les [réglages du fabricant](#manufacturer-settings) pour votre appareil. Si l’échec persiste, utilisez un démarrage manuel.

## L’association sans fil n’aboutit pas
{: #wireless-pairing-does-not-finish }

- Restez connecté au Wi-Fi et vérifiez que le débogage sans fil est activé.
- Autorisez les notifications de Porter pour saisir le code. Autorisez aussi les appareils à proximité ou le réseau local si Android le demande.
- Gardez le dialogue de code Android ouvert pendant la saisie dans la notification Porter. Si le code expire, ouvrez un nouveau dialogue.
- Dans le dialogue intégré de Porter, utilisez le port d’association du dialogue de code, pas le port de connexion de l’écran principal du débogage sans fil.
- Si un VPN ou une restriction du réseau bloque la détection, essayez un réseau autorisant la communication entre appareils.
- Sur les appareils Xiaomi/POCO avec MIUI, la notification d’association peut refuser la saisie. Dans les paramètres Android, réglez le style des notifications sur **Android** dans **Notifications**, **Notification shade**, ou sélectionnez **Boîte de dialogue dans l’application** dans **Paramètres**, **Démarrage**, **Méthode d’association** dans Porter.

Si un code a été refusé, choisissez **Réessayer** dans la notification. Si la notification est absente ou affiche encore un ancien code, revenez à **Association** dans Porter et choisissez **Relancer l’association**. Fermez l’ancien dialogue de code d’Android, ouvrez-en un nouveau, puis saisissez le nouveau code. Il n’est pas nécessaire de vider le cache ou les données de Porter.

Sur Android TV, Porter affiche un résultat lorsque l’association réussit, échoue ou expire. Choisissez **Réessayer** après un échec ; réactivez le service d’accessibilité d’association si cela vous est demandé. Si Porter ne s’ouvre pas automatiquement, ouvrez-le pour voir le résultat enregistré. Une association réussie est suivie d’une étape **Démarrer** distincte.

Les nouvelles associations apparaissent sous le nom **Porter** dans la liste des appareils associés d’Android. Une entrée existante peut encore s’appeler **shizuku** tant que vous ne l’avez pas oubliée pour refaire l’association. Renommer le libellé affiché n’oblige pas à remplacer la clé enregistrée, et une association existante peut continuer de fonctionner. Ce libellé est indépendant des badges d’API Shizuku dans la liste des applications de Porter.

Si le débogage sans fil est indisponible ou instable, [démarrez depuis un ordinateur](/setup#with-a-computer).

## L’ordinateur ne trouve pas l’appareil
{: #the-computer-cannot-find-the-device }

Exécutez `adb devices`. Si `unauthorized` apparaît, déverrouillez l’appareil et acceptez la demande de débogage. Si rien ne s’affiche, vérifiez le débogage USB, essayez un câble USB de données et un autre port, puis vérifiez si le pilote USB du fabricant est nécessaire.

Si la commande de démarrage signale un fichier absent, copiez une nouvelle commande depuis **Voir la commande** dans Porter.

## Porter s’arrête régulièrement
{: #porter-keeps-stopping }

Vérifiez d’abord si l’appareil a redémarré ou si Android a désactivé le débogage. Si Porter a été démarré via l’accès par débogage, désactiver le débogage USB ou les options pour les développeurs l’arrête. Relancez Porter si nécessaire.

Si l’appareil reste allumé, vérifiez les réglages du fabricant concernant la batterie et l’exécution en arrière-plan de Porter. Autorisez cette activité si elle est limitée. Les changements de réseau et les adaptations d’Android par le fabricant peuvent affecter le débogage. Consultez les [réglages du fabricant](#manufacturer-settings) pour les causes connues propres à certains appareils.

Pour que Porter redémarre le service après un arrêt inattendu, activez **Chien de garde** dans **Paramètres**, **Démarrage**. Le chien de garde utilise le même mode de démarrage et les mêmes conditions qu’un [démarrage par automatisation](/setup#start-and-stop-from-other-apps), y compris l’association sans fil lorsqu’il passe par le débogage sans fil. Pour des redémarrages sans Wi-Fi jusqu’au prochain redémarrage de l’appareil, consultez **Garder ADB via TCP jusqu’au redémarrage** dans la [configuration du débogage sans fil](/setup#wireless-debugging). Une tentative de redémarrage sans root peut réactiver le débogage ; désactivez donc le chien de garde avant de désactiver le débogage. Le chien de garde s’exécute dans l’application Porter, si bien que les restrictions de batterie d’Android peuvent aussi l’arrêter. Autorisez l’activité en arrière-plan lorsque Porter le demande.

Signalez les arrêts répétés avec le modèle, la version Android, le mode de démarrage et ce qui s’est passé juste avant l’arrêt.

## Réglages du fabricant
{: #manufacturer-settings }

Ces réglages proviennent de guides de dépannage Shizuku de la communauté et n’ont pas encore été vérifiés avec Porter sur des appareils physiques. Leurs noms et emplacements varient selon la version du système.

- Changer le mode USB peut arrêter Porter lorsqu’il a été démarré via l’accès par débogage, y compris lorsqu’un câble USB relie l’appareil à Android Auto. Le [chien de garde](#porter-keeps-stopping) peut ensuite le redémarrer.
- Samsung : composez `*#0808#` dans l’application Téléphone, sélectionnez **MTP + ADB** et confirmez avec **OK**, même si cette option était déjà sélectionnée.
- Sony : ne sélectionnez aucune option dans la boîte de dialogue qui apparaît après le branchement d’un câble USB. Cela change le mode USB.
- Autres appareils : dans les options pour les développeurs, réglez **Configuration USB par défaut** sur **Charging only** ou **Aucun transfert de données**.
- Huawei avec EMUI : activez **Allow ADB debugging in "Charge only" mode** dans les options pour les développeurs.
- Xiaomi/POCO avec MIUI : désactivez l’analyse dans l’application **Sécurité**. Elle peut désactiver les options pour les développeurs.
- ZTE : ouvrez **Paramètres**, **Batterie**, **Optimize by Scenes**, **Sleep Mode**, puis activez-le et désactivez-le. Il peut être actif tout en apparaissant désactivé, et empêche alors les démarrages la nuit.
- De nombreux systèmes, notamment ceux des fabricants chinois, proposent un réglage **Démarrage automatique** par application. Activez-le pour Porter.
- Les applications de pare-feu, de blocage des publicités et de VPN peuvent bloquer la connexion réseau nécessaire à un démarrage par débogage sans fil. Excluez-en Porter.

Si les réglages de l’appareil ne suffisent pas à maintenir Porter en arrière-plan, vous pouvez autoriser l’activité en arrière-plan depuis un ordinateur :

```sh
adb shell cmd appops set eu.darken.porter RUN_IN_BACKGROUND allow
adb shell cmd appops set eu.darken.porter RUN_ANY_IN_BACKGROUND allow
```

Ces commandes s’appliquent à l’application Porter, qui exécute le chien de garde et le démarrage automatique.

## Une application ne peut pas se connecter
{: #an-app-cannot-connect }

1. Vérifiez que Porter est en cours d’exécution.
2. Vérifiez [si l’application nécessite Porter Compatibility](/compatibility).
3. Si elle propose un sélecteur de service, choisissez Porter, forcez son arrêt dans les paramètres Android et rouvrez-la.
4. Activez son intégration et acceptez la demande de Porter.
5. Vérifiez l’application dans **Applications** de Porter et assurez-vous que **Autoriser l’accès des applications** est activé.

Avec le compagnon, les deux APK doivent provenir de la même source de publication et avoir des certificats de signature concordants. Désinstaller le compagnon empêche les anciens clients d’utiliser Porter.

## Android refuse d’installer un APK
{: #android-wont-install-an-apk }

Pour installer à la main l’APK **Porter Compatibility** distinct, désinstallez d’abord Shizuku. Le compagnon ne peut pas mettre à jour une installation Shizuku signée différemment, même si Android reconnaît la même identité d’application. Le remplacement intégré de Porter désinstalle Shizuku pour vous.

Pour Porter, une ancienne version de développement peut avoir une signature différente de la version publique. Android refuse alors l’installation par-dessus. Désinstaller l’ancienne version supprime aussi ses données ; notez votre configuration avant de le faire. Réinstallez depuis la source souhaitée et autorisez à nouveau vos applications.

## Un avertissement d’installation sur téléviseur ne peut pas être sélectionné avec la télécommande
{: #a-tv-installation-warning-cannot-be-selected-with-the-remote }

L’avertissement Play Protect et ses boutons **Plus de détails** ou **Installer quand même** appartiennent au programme d’installation d’Android. Porter ne peut pas modifier leur comportement de focus à la télécommande, et l’avertissement seul n’explique pas pourquoi Google a signalé un APK.

Vérifiez que l’APK provient de la [page des versions de Porter](https://github.com/d4rken-org/porter/releases). Si vous décidez de continuer après avoir lu l’avertissement, une souris USB ou Bluetooth permet parfois de sélectionner ces boutons. Si vous disposez déjà d’une connexion ADB autorisée vers le téléviseur, vous pouvez aussi installer l’APK téléchargé depuis cet ordinateur :

```sh
adb -s TV_SERIAL install -r /chemin/vers/porter-compat.apk
```

Remplacez `TV_SERIAL` par l’entrée du téléviseur dans `adb devices` et utilisez le chemin réel de l’APK téléchargé. Android peut toujours bloquer l’installation ou demander une confirmation. Cela ne corrige pas les commandes de Play Protect et ne garantit pas que l’installation soit autorisée.

Si l’installation reste bloquée, signalez le texte exact de l’avertissement, le modèle du téléviseur, la version d’Android et la version de Porter Compatibility. Les applications prenant directement en charge Porter n’ont pas besoin de l’APK de compatibilité.

## L’accès est autorisé, mais une opération échoue
{: #access-is-allowed-but-an-operation-still-fails }

Le débogage offre moins de droits que le root. Android et les fabricants imposent des limites supplémentaires ; Porter ne peut pas rendre toutes les opérations possibles. Vérifiez aussi les exigences de l’application cliente.

Sur Xiaomi/POCO avec MIUI, les options pour les développeurs peuvent proposer **Débogage USB (paramètres de sécurité)** séparément. Le débogage USB ordinaire peut laisser la gestion des applications restreinte. Activez ce réglage supplémentaire pour ces opérations, puis redémarrez Porter. Son nom et sa disponibilité varient selon le système.

Certains systèmes OPPO/OnePlus proposent **Surveillance des autorisations** dans les options pour les développeurs. Ce réglage limite le débogage. Le désactiver peut permettre l’opération, mais modifie une protection du fabricant. Certains systèmes Meizu avec Flyme proposent **Flyme payment protection** dans les options pour les développeurs, avec le même effet. Ces solutions viennent du [guide Shizuku original](https://shizuku.rikka.app/guide/setup/) et de guides Shizuku de la communauté, et n’ont pas encore été vérifiées avec Porter sur des appareils physiques.

## La version affichée pendant l’exécution est différente
{: #the-version-shown-while-running-is-different }

L’entrée **Version** dans **Paramètres** indique la version de l’application Porter. Touchez la carte du service pour ouvrir **Service**. Cet écran affiche l’application installée et le service en cours d’exécution avec leurs noms de version, codes de version et identifiants de build, ainsi que la version de l’API Shizuku compatible. Pour partager des informations de diagnostic, [enregistrez un journal de débogage](#report-a-problem) dans **Paramètres**, **Aide et assistance**. La version API décrit la compatibilité, pas la version de Porter. Un build différent affiche **Mise à jour du service disponible**. Les fonctions compatibles restent utilisables ; ouvrir Porter ne redémarre pas le service. Touchez **Mettre à jour le service** sur l’écran Service depuis l’utilisateur Android principal et confirmez pour appliquer le build installé avec les privilèges du service en cours d’exécution, sans ordinateur ni nouvelle connexion de débogage sans fil. Les applications connectées sont brièvement déconnectées et les autorisations sont conservées. Si le remplacement échoue, utilisez **Réessayer la mise à jour** tant que l’ancien service fonctionne encore, ou redémarrez-le avec votre méthode habituelle.

Dans **Paramètres**, **Mettre à jour le service automatiquement** vérifie, après une mise à jour de l’application Porter, s’il existe un service en cours d’exécution avec un build différent. L’option est désactivée par défaut. Android peut retarder les tâches en arrière-plan ; le bouton de mise à jour manuelle reste disponible. Un service arrêté reste arrêté. Les mises à jour échouées ou interrompues sont affichées sur l’écran d’accueil, y compris lorsque le chien de garde est activé.

## Signaler un problème
{: #report-a-problem }

Touchez l’icône des paramètres dans Porter, puis **Aide et assistance**. Contactez l’assistance par e-mail, rejoignez la [communauté Discord](https://discord.gg/5hXXgwKNgm) ou [ouvrez un signalement](https://github.com/d4rken-org/porter/issues).

Pour joindre un journal, choisissez **Enregistrer un journal de débogage**, reproduisez le problème, puis **Arrêter l’enregistrement**. Sélectionnez l’enregistrement dans le formulaire de contact ou partagez-le depuis **Journaux de débogage enregistrés**. Les journaux restent sur votre appareil jusqu’au partage. Ils peuvent contenir des noms d’applications, des informations sur l’appareil et des actions effectuées via Porter.

Indiquez :

- La version de Porter et la présence de Porter Compatibility.
- Le modèle de l’appareil et la version Android.
- Le mode de démarrage : sans fil, ordinateur ou root.
- L’application concernée et sa version.
- Vos actions, le résultat attendu et le résultat obtenu.

Vérifiez les captures et journaux avant de les joindre afin de retirer les informations personnelles. N’incluez ni codes d’association sans fil ni clés privées.
