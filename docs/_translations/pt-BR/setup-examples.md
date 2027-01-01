---
title: Exemplos de configuração
lang: pt-BR
translation_key: setup-examples
language_name: Português (Brasil)
description: Exemplos passo a passo que combinam as configurações de inicialização do Porter para objetivos comuns.
---
# Exemplos de configuração
{: #setup-examples }

Cada configuração abaixo parte de um Porter que já funciona: instalado e iniciado com sucesso uma vez. Se ainda não fez isso, siga primeiro [Instalar e iniciar o Porter](/setup). As inicializações automáticas só funcionam no usuário principal do dispositivo. Elas usam root se da última vez você iniciou o Porter com root. Caso contrário, a menos que o dispositivo já esteja configurado para usar o ADB por uma porta TCP, o Porter precisa estar [pareado pela depuração por Wi-Fi](/setup#wireless-debugging), mesmo que você normalmente o inicie pelo computador.

| Quero que o Porter… | Configuração |
| --- | --- |
| funcione o tempo todo, inclusive após uma reinicialização | [Sempre em execução](#always-running) |
| volte a funcionar quando eu estiver longe do Wi-Fi | [Reinícios sem Wi-Fi](#restarts-without-wi-fi) |
| funcione só enquanto um app ou uma automação precisar dele | [Iniciado sob demanda](#started-on-demand) |
| deixe o mínimo possível de acesso de depuração aberto | [Depuração desativada quando não for necessária](#debugging-off-when-not-needed) |
| inicie após uma reinicialização sem nenhum Wi-Fi | [Sem Wi-Fi após uma reinicialização](#no-wi-fi-after-a-restart) |

## Sempre em execução
{: #always-running }

O Porter inicia após a reinicialização do dispositivo e inicia de novo se parar inesperadamente.

Funciona com: root ou depuração por Wi-Fi no Android 11 ou mais recente (Android TV: 13 ou mais recente) com Wi-Fi após a reinicialização. Android TVs mais antigas também podem usar esta configuração se já aceitarem ADB por TCP.

1. Em **Configurações**, **Inicialização**, ative **Iniciar na inicialização** e **Watchdog**. Se você usa **Manter o ADB por TCP até reiniciar**, abra **Status e detalhes** dessa opção e confira se **Parar o Porter após o início na inicialização** está desativada.
2. Se o Porter mostrar **Operação em segundo plano** ou **Alertas em segundo plano** em **Configurações**, **Inicialização**, toque no item e siga as etapas. Sem essas etapas, o Android pode parar o Porter em segundo plano, e o Porter não consegue avisar quando uma inicialização falha.
3. Sem root, se o Porter puder ficar mais de 7 dias sem ser iniciado, ative **Disable adb authorization timeout** nas opções do desenvolvedor; caso contrário, o Android esquece o pareamento. Isso também mantém autorizados, mesmo sem uso, todos os computadores e apps que você autorizou antes. [Mais sobre a expiração da autorização](/setup#authorization-timeout).

Sem root, as inicializações automáticas precisam de Wi-Fi, a menos que o ADB já esteja configurado para usar uma porta TCP. Para a depuração por Wi-Fi, o Porter aguarda uma rede que o Android considere não limitada. No Android 11 e 12, o Android pede para você permitir a rede Wi-Fi novamente após cada reinicialização; toque em **Permitir** quando a solicitação aparecer. Para que o Porter também reinicie durante o dia sem Wi-Fi, adicione [Reinícios sem Wi-Fi](#restarts-without-wi-fi).

## Reinícios sem Wi-Fi
{: #restarts-without-wi-fi }

Após cada reinicialização, inicie o Porter uma vez pela depuração por Wi-Fi, com Wi-Fi. Em seguida, o Porter tenta mudar o ADB para TCP. Quando a mudança dá certo, o watchdog e os apps de automação podem iniciar o Porter novamente sem nenhuma rede até a próxima reinicialização.

Funciona com: Android 11 ou mais recente; no Android TV, Android 13 ou mais recente.

1. Em **Configurações**, **Inicialização**, ative **Manter o ADB por TCP até reiniciar** e confirme.
2. Opcional: antes de iniciar o Porter, abra **Status e detalhes** e escolha **Aleatória** em **Porta**. Assim, cada mudança escolhe uma porta nova, que scanners de rede têm menos chance de encontrar. Alterar essa escolha não move uma porta já aberta.
3. Depois de ativar a opção, inicie o Porter pela depuração por Wi-Fi. Se o Porter já estiver em execução e o ADB ainda não estiver em TCP, pare o Porter e inicie-o novamente. Após cada reinicialização do dispositivo, faça isso você mesmo ou deixe que **Iniciar na inicialização** faça. Iniciar pelo computador ou com root não muda o ADB para TCP.
4. Abra **Status e detalhes** e confira se o ADB está configurado para usar uma porta TCP. O Porter não faz a mudança enquanto o serviço original do Shizuku estiver em execução e tiver sido iniciado pelo ADB.

Até a próxima reinicialização, o ADB continua configurado para usar essa porta. Enquanto a depuração USB estiver ativada, o ADB aceita conexões nela vindas de todas as redes às quais o dispositivo se conectar, sem criptografia, mesmo com o Porter parado. Com **Desativar a depuração USB ao parar**, o Porter tenta desativar a depuração USB quando você o para. A porta fecha quando a depuração USB é desativada e abre de novo quando a depuração USB é reativada. Computadores que você não permitiu antes ainda precisam da sua aprovação no dispositivo. Cada mudança reinicia o ADB, o que desconecta computadores e encerra qualquer outra coisa iniciada pelo ADB. Use isso apenas se você confia nas redes às quais se conecta. Para remover a configuração TCP antes da próxima reinicialização, desative **Manter o ADB por TCP até reiniciar** e escolha **Fechar agora**. Isso reinicia o ADB, o que para o Porter e qualquer outra coisa iniciada pelo ADB. Confira se o Porter informa que a porta foi fechada. Se o Porter não conseguir acessar o ADB porque a depuração USB está desativada, ative a depuração USB e tente novamente, ou reinicie o dispositivo. Reativar a depuração USB reabre a porta temporariamente. [Mais sobre manter o ADB por TCP](/setup#keep-adb-on-tcp-until-reboot).

## Iniciado sob demanda
{: #started-on-demand }

Um app de automação ou um app com suporte a isso inicia o serviço do Porter quando precisa de acesso ADB e o para depois. Quando o ADB está em TCP, isso também funciona sem Wi-Fi.

Funciona com: Android 11 ou mais recente, com Wi-Fi quando o dispositivo inicia; no Android TV, Android 13 ou mais recente.

1. Configure [Reinícios sem Wi-Fi](#restarts-without-wi-fi) com **Iniciar na inicialização** ativado. Você pode deixar o **Watchdog** desativado.
2. Em **Manter o ADB por TCP até reiniciar**, **Status e detalhes**, ative **Parar o Porter após o início na inicialização**.
3. Abra **Configurações**, **Controle o Porter com apps de automação** e insira o token no seu app de automação ou no app que inicia o Porter. [Detalhes do broadcast](/setup#start-and-stop-from-other-apps).
4. Opcional: em **Configurações**, **Inicialização**, ative **Desativar a depuração USB ao parar**. Quando um app para o Porter ou o Porter para sozinho após um início na inicialização, o Porter tenta desativar a depuração USB. Isso fecha a porta TCP até a depuração USB ser reativada. Também desconecta computadores e apps que usam o ADB e encerra qualquer outra coisa iniciada pelo ADB.

Após uma reinicialização, o Porter inicia automaticamente e para de novo se esse início foi feito pelo ADB em TCP. Ele continua em execução se, em vez disso, foi iniciado pela depuração por Wi-Fi, ou se um app de automação já pediu que ele iniciasse. Sem a etapa 4, parar o Porter não fecha a porta TCP; ela fica aberta até a próxima reinicialização, a menos que você a feche antes. Com a etapa 4, uma inicialização sem root reativa a depuração USB se o Porter ainda puder alterar essa configuração. Caso contrário, ative-a nas opções do desenvolvedor e inicie o Porter uma vez você mesmo. Qualquer app que conheça o token pode iniciar e parar o Porter, então insira-o apenas em apps confiáveis.

## Depuração desativada quando não for necessária
{: #debugging-off-when-not-needed }

O Porter desativa a depuração por Wi-Fi depois de iniciar por ela e tenta desativar a depuração USB quando você para o Porter. Ativar essas opções não altera um Porter em execução; elas valem a partir do próximo início ou da próxima parada.

Funciona com: Android 11 ou mais recente; no Android TV, Android 13 ou mais recente. A etapa 2 também funciona em telefones mais antigos.

1. Em **Configurações**, **Inicialização**, ative **Desativar a depuração por Wi-Fi**.
2. Ative **Desativar a depuração USB ao parar**. Essa opção atua quando você para o Porter, quando um app de automação o para e quando o Porter para sozinho após um início na inicialização, mas só se o Porter foi iniciado pelo ADB. Ela não altera a depuração USB após uma inicialização com root. Também deixa a depuração USB ativada enquanto o serviço original do Shizuku iniciado pelo ADB estiver em execução, se o Porter não conseguir verificar o que está em execução pelo ADB ou se outra inicialização já estiver aguardando.
3. Opcional: configure também [Reinícios sem Wi-Fi](#restarts-without-wi-fi). Depois que o Porter tiver mudado o ADB para TCP, as inicializações seguintes podem usar essa porta sem reativar a depuração por Wi-Fi. Até a próxima reinicialização, o ADB escuta nessa porta, sem criptografia, em todas as redes às quais o dispositivo se conectar enquanto a depuração USB estiver ativada. Quando a etapa 2 desativa a depuração USB, a porta fecha até a depuração USB ser reativada. Se o Android pedir de novo para permitir a depuração por Wi-Fi nesta rede depois que o Porter estiver em execução em TCP, toque em **Cancelar**; o Porter continua em execução.

Desativar a depuração por Wi-Fi desconecta computadores e apps que a usam. Desativar a depuração USB desconecta computadores e apps que usam o ADB e encerra tudo o que foi iniciado pelo ADB. Sem root, **Iniciar na inicialização**, o watchdog e as inicializações por automação podem reativar a depuração USB. Se o ADB ainda não estiver configurado para usar uma porta TCP, eles também podem reativar a depuração por Wi-Fi. O Android pode então pedir para você permitir a rede novamente. A depuração USB continua ativada enquanto o Porter é executado por acesso de depuração, porque o Porter precisa dela.

Para manter a depuração totalmente desativada, desative **Iniciar na inicialização** e **Watchdog**, desative as automações que iniciam o Porter e pare o Porter. Se a depuração ainda estiver ativada depois disso, por exemplo sem a etapa 2 ou após uma inicialização com root, desative-a nas opções do desenvolvedor. [Mais sobre as configurações de depuração](/setup#keep-debugging-off).

## Sem Wi-Fi após uma reinicialização
{: #no-wi-fi-after-a-restart }

Com root, o Porter inicia após uma reinicialização sem esperar pelo Wi-Fi: inicie o Porter com root uma vez e depois ative **Iniciar na inicialização**.

Sem root, a inicialização automática precisa de Wi-Fi após uma reinicialização, a menos que o dispositivo já aceite ADB por uma porta TCP. O Android fecha a porta temporária aberta por **Manter o ADB por TCP até reiniciar** quando o dispositivo reinicia. Você ainda pode iniciar o Porter manualmente por um computador via USB, sem Wi-Fi; consulte [Com um computador](/setup#with-a-computer).
