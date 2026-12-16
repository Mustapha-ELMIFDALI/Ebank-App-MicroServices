# Démonstration E-Bank : script pas à pas

Ce script suit la partie « Démonstration et livrables » du sujet. Données fictives, comptes de démonstration de
[keycloak/ebank-realm.json](../keycloak/ebank-realm.json). Durée : environ 10 minutes.

## Avant de commencer

1. Docker Desktop démarré, puis :

   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\start-all.ps1 -Build
   ```

2. Deux fenêtres de navigateur : une normale pour le client, une privée pour le conseiller.
3. Telegram ouvert sur le bot (`TELEGRAM_BOT_USERNAME` dans `.env`).

| Rôle | Utilisateur | Mot de passe |
|---|---|---|
| Client | `client1` (ou `mustapha`) | `client1-demo` (ou `mustapha-demo`) |
| Autre client | `client2` | `client2-demo` |
| Conseiller | `conseiller1` | `conseiller1-demo` |

Les captures à prendre sont indiquées à chaque étape. Enregistrez-les dans `docs/screens/` sous le nom donné.

## 1. Lier le compte Telegram (client)

1. Fenêtre client : connexion avec `client1`, menu **Credit**, carte **Telegram**, bouton **Link Telegram**.
   Le code apparaît avec la commande à envoyer. — capture `60-telegram-code-angular.jpg`
2. Dans Telegram, avant la liaison, envoyer `/credit` : le bot répond que le compte n'est pas lié. — capture `61-telegram-not-linked.jpg`
3. Envoyer `/link CODE` (ou cliquer **Open Telegram**) : le bot confirme la liaison au nom d'Amina Alaoui. — capture `62-telegram-linked.jpg`

## 2. Deux demandes du même client

1. Fenêtre client : déposer 50 000 MAD sur 24 mois depuis le formulaire, vérifier le récapitulatif, confirmer.
   Noter la référence.
2. Telegram : `/credit`, puis `75000`, puis `36`. Le bot affiche le récapitulatif et attend « oui ». — capture `63-telegram-summary.jpg`
3. Répondre `oui` : le bot renvoie la référence. — capture `64-telegram-reference.jpg`
4. Fenêtre client, **Refresh** : les deux demandes sont là, l'une marquée **Web**, l'autre **Telegram**. — capture `65-client-two-channels.jpg`

## 3. Échange interrompu

1. Telegram : `/credit 20000 12`, le récapitulatif s'affiche.
2. Répondre `non` (ou ne pas répondre pendant 15 minutes) : « Demande annulée. Rien n'a été envoyé. » — capture `66-telegram-cancelled.jpg`
3. Fenêtre client, **Refresh** : aucune demande de 20 000 MAD.

## 4. Décision du conseiller

1. Fenêtre conseiller : connexion avec `conseiller1`, menu **Advisor**. Les deux demandes apparaissent, canal Web et
   Telegram ; le compteur **Pending** les compte. — capture `67-advisor-two-requests.jpg`
2. **Decide** sur la demande Telegram, **Refuse**, motif « Revenus insuffisants ». Les compteurs et le délai moyen
   changent. — capture `68-advisor-decided.jpg`
3. Fenêtre client : la cloche affiche la décision, la demande passe à **Refused** avec le motif. — capture `69-client-notified.jpg`

## 5. Extension : suivi depuis Telegram

1. Telegram : `/mesdemandes`. La demande Telegram est **refusée** avec son motif, la demande web est **en attente**. — capture `70-telegram-tracking.jpg`

## 6. Droits côté serveur

Ces vérifications sont automatiques :

```powershell
node tests\credit.test.mjs
node tests\telegram.test.mjs
```

Elles montrent qu'un autre client (`client2`) reçoit 403 sur la demande de `client1`, qu'un client reçoit 403 sur le
tableau de bord et sur la décision, et qu'un token client reçoit 403 sur les outils MCP. — capture `71-tests.jpg`
(la fin des deux commandes, avec « passed, 0 failed »)

## 7. Kafka : consommateur arrêté, puis rejeu

1. Arrêter `notification-service` (le processus Java du port 8062, ou `scripts\stop-all.ps1` puis relancer sans lui).
2. Fenêtre conseiller : accepter la demande web de `client1` avec un motif.
3. Relancer `notification-service` : la notification arrive chez le client. — capture `72-notification-after-restart.jpg`
4. Fenêtre conseiller : **Replay event** sur cette demande. Le client a toujours une seule notification pour elle. —
   capture `73-replay-no-duplicate.jpg`

## Captures à fournir

| Fichier | Contenu |
|---|---|
| `60-telegram-code-angular.jpg` | Code de liaison dans E-Bank |
| `61-telegram-not-linked.jpg` | Bot : compte non lié |
| `62-telegram-linked.jpg` | Bot : compte lié |
| `63-telegram-summary.jpg` | Bot : récapitulatif avant « oui » |
| `64-telegram-reference.jpg` | Bot : référence de la demande |
| `65-client-two-channels.jpg` | Espace client : demandes Web et Telegram |
| `66-telegram-cancelled.jpg` | Bot : demande annulée |
| `67-advisor-two-requests.jpg` | Conseiller : les deux demandes |
| `68-advisor-decided.jpg` | Conseiller : demande Telegram refusée, compteurs |
| `69-client-notified.jpg` | Client : notification et statut |
| `70-telegram-tracking.jpg` | Bot : `/mesdemandes` |
| `71-tests.jpg` | Résultats des tests |
| `72-notification-after-restart.jpg` | Notification reçue après redémarrage du consommateur |
| `73-replay-no-duplicate.jpg` | Rejeu sans doublon |
