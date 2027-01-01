---
title: Instalar e iniciar o Porter
lang: pt-BR
translation_key: setup
language_name: Português (Brasil)
description: Baixe o Porter no GitHub Releases e siga estas etapas.
---
# Instalar e iniciar o Porter
{: #install-and-start-porter }

Baixe o Porter no [GitHub Releases](https://github.com/d4rken-org/porter/releases) e siga estas etapas.

## Instalação
{: #install }

1. Baixe o APK do Porter na seção **Assets** da versão. Os arquivos ZIP e TAR de código-fonte não são apps Android.
2. Abra o APK no dispositivo. Se o Android solicitar, permita que seu navegador ou gerenciador de arquivos instale apps dessa fonte.
3. Abra o Porter.

Para apps com suporte direto ao Porter, basta instalar o Porter. Se um app só oferece suporte ao Shizuku, abra **Compatibilidade com o Shizuku** na versão FOSS para instalar o complemento incluído e revisar a substituição e a importação antes de remover o Shizuku. O APK **Porter Compatibility** separado da mesma versão também continua disponível. Na instalação manual, desinstale o Shizuku primeiro: o complemento não pode ser instalado junto com ele. Mantenha o complemento instalado enquanto usar esses apps com o Porter. Consulte o [guia de compatibilidade](/compatibility).

## Escolha como iniciar
{: #choose-how-to-start }

Os métodos de inicialização aparecem diretamente na tela inicial enquanto o serviço está parado.

| Seu dispositivo | Método de inicialização |
| --- | --- |
| Android 11 ou mais recente com depuração por Wi-Fi | [Depuração por Wi-Fi](#wireless-debugging) |
| Android 7.0 ou mais recente e um computador | [Depuração USB](#with-a-computer) |
| Já tem root | [Root](#root) |

## Depuração por Wi-Fi
{: #wireless-debugging }

Você precisa de uma conexão Wi-Fi e Android 11 ou mais recente. Alguns fabricantes restringem a depuração por Wi-Fi; se ela não estiver disponível, use um computador.

1. Ative as **Opções do desenvolvedor** nas configurações do Android. Geralmente, abra **Sobre o telefone** e toque sete vezes em **Número da versão**. O local varia conforme o dispositivo.
2. Nas opções do desenvolvedor, ative **Depuração USB** e **Depuração por Wi-Fi**. Aceite a solicitação de autorização da rede, se aparecer.
3. No Porter, toque em **Pareamento** na seção de inicialização por depuração por Wi-Fi. Permita notificações e, se solicitado, acesso a dispositivos próximos ou à rede local.
4. Abra as configurações de **Depuração por Wi-Fi** do Android e toque em **Parear o dispositivo com um código de pareamento**. Mantenha esse diálogo aberto.
5. Expanda a notificação de pareamento do Porter e digite o código mostrado pelo Android. Aguarde a confirmação do pareamento.
6. Volte ao Porter e toque em **Iniciar** na seção de depuração por Wi-Fi.
7. Confirme que o Porter indica que está em execução.

O Porter deixa a depuração do Android ativada quando para. Você pode desativá-la nas opções do desenvolvedor quando não precisar mais desse acesso. Para que a depuração USB seja desativada sempre que você parar o Porter, ative a opção **Desativar a depuração USB ao parar** em **Configurações**, **Inicialização**. Ela atua em **Parar o Porter**, na [ação STOP](#start-and-stop-from-other-apps) e quando o Porter para sozinho após um início na inicialização, e só quando o Porter foi iniciado pelo ADB. Isso desconecta computadores e apps que usam o ADB, e tudo o que foi iniciado pelo ADB é encerrado. O Porter deixa a depuração USB ativada enquanto o serviço original do Shizuku iniciado pelo ADB estiver em execução. **Iniciar na inicialização**, o watchdog e as [inicializações por automação](#start-and-stop-from-other-apps) podem reativar a depuração quando tentam iniciar o Porter sem root. Para manter a depuração desativada, desative **Iniciar na inicialização** e **Watchdog** em **Configurações**, **Inicialização** e desative as automações que iniciam o Porter. Para que a depuração por Wi-Fi seja desativada sempre que o Porter iniciar por ela, ative a opção **Desativar a depuração por Wi-Fi** em **Configurações**, **Inicialização**. Isso desconecta computadores e apps que usam a depuração por Wi-Fi, e o Android pode pedir para permitir a rede novamente na próxima inicialização, incluindo reinicializações automáticas.
{: #keep-debugging-off }

**Manter o ADB por TCP até reiniciar** (Configurações, Inicialização) permite que o Porter reinicie sem Wi-Fi até a próxima reinicialização do dispositivo. Após uma inicialização pela depuração por Wi-Fi, o Porter muda o ADB por padrão para a porta TCP 5555. Isso reinicia o ADB: computadores e apps conectados são desconectados e tudo o que eles iniciaram pelo ADB é encerrado. O Porter informa o que a mudança encerrou, na saída da inicialização ou, em uma inicialização em segundo plano, em uma notificação. O Porter não faz a mudança enquanto o serviço original do Shizuku estiver em execução e tiver sido iniciado pelo ADB; o Shizuku iniciado com root continua em execução. Até a reinicialização, o ADB continua configurado nessa porta e, enquanto a depuração USB estiver ativada, escuta nela sem criptografia em todas as redes às quais o dispositivo se conectar; as conexões continuam precisando de autorização. Com **Desativar a depuração USB ao parar**, a porta fica fechada enquanto o Porter está parado e abre de novo quando o próximo início reativa a depuração USB. Em **Porta**, dentro de **Status e detalhes** da opção, escolha **Aleatória** para que cada mudança use uma porta nova, que scanners de rede têm menos chance de encontrar, ou **Personalizada** para uma porta fixa de sua escolha (de 1024 a 65535). Ao desativar a opção, o Porter oferece fechar a porta imediatamente, o que para o Porter. Para fechar a porta, o ADB precisa estar acessível: se a depuração USB estiver desativada, ative-a e tente novamente, ou reinicie o dispositivo. Se o Android perguntar "Permitir a depuração USB?", permita. Se ele pedir de novo para permitir a depuração por Wi-Fi nesta rede, o Porter continua em execução com qualquer resposta. **Parar o Porter após o início na inicialização**, em **Status e detalhes**, requer **Iniciar na inicialização**: o Porter para de novo logo após um início na inicialização feito pelo ADB em TCP, para que apps de automação possam iniciá-lo mais tarde sem Wi-Fi até a próxima reinicialização. O Porter continua em execução se esse início foi feito pela depuração por Wi-Fi, por exemplo porque a mudança não foi feita, ou se um app de automação já solicitou o Porter.
{: #keep-adb-on-tcp-until-reboot }

Para combinar essas configurações para um objetivo, como reinícios sem Wi-Fi ou manter a depuração desativada, consulte [Exemplos de configuração](/setup-examples).

Normalmente, o pareamento só precisa ser feito uma vez. Iniciar o serviço é uma etapa separada, necessária novamente após reiniciar o dispositivo. Se o Android esquecer o pareamento, repita essas etapas. Por padrão, o Android revoga autorizações de depuração que não foram usadas por 7 dias. Se às vezes você passa mais tempo sem iniciar o Porter, ative **Disable adb authorization timeout** nas opções do desenvolvedor. Isso desativa a expiração automática de todas as autorizações de depuração salvas, não só a do Porter, então computadores e apps autorizados antes continuam autorizados mesmo sem uso.
{: #authorization-timeout }

Se você escolheu o diálogo dentro do app em **Configurações**, **Inicialização**, **Método de pareamento**, aguarde o diálogo do Porter encontrar o serviço e digite o código ali. Se ele pedir uma porta, use a porta de pareamento do diálogo de código do Android, não a porta de conexão da tela principal de depuração por Wi-Fi.

### Android TV
{: #android-tv }

Em uma TV com depuração por Wi-Fi, escolha **Pareamento** no Porter e siga as instruções para ativar o serviço de acessibilidade de pareamento. Em até um minuto, abra as **Opções do desenvolvedor**, **Depuração por Wi-Fi** e depois **Parear o dispositivo com um código de pareamento**. Mantenha esse diálogo aberto enquanto o Porter lê o código e conclui o pareamento.

O Porter mostra um painel de progresso sobre a tela do código de pareamento. Deixe essa tela aberta até o resultado do pareamento aparecer. Em seguida, o Porter abre a tela de resultado e desativa o serviço de acessibilidade de pareamento. Essa tela confirma quando o serviço está desativado, independentemente de o pareamento ter funcionado. Escolha **Iniciar** após um resultado positivo ou **Tentar novamente** após uma falha ou tempo esgotado. Se o Porter não abrir sozinho, abra-o para ver o resultado. Para controles de instalação que não podem ser selecionados pelo controle remoto, consulte os [avisos de instalação na TV](/troubleshooting#a-tv-installation-warning-cannot-be-selected-with-the-remote).

## Com um computador
{: #with-a-computer }

1. Instale o [Android SDK Platform-Tools](https://developer.android.com/tools/releases/platform-tools) do Google no computador.
2. Ative as opções do desenvolvedor e a **Depuração USB** no dispositivo Android.
3. Conecte o dispositivo com um cabo USB de dados. Desbloqueie-o e aprove a conexão de depuração. Autorize apenas computadores confiáveis.
4. Abra um terminal na pasta Platform-Tools e execute `adb devices`. No Windows PowerShell, use `./adb.exe devices`; no macOS ou Linux, use `./adb devices` se o ADB não estiver no PATH.
5. No Porter, encontre a seção de inicialização com computador e toque em **Ver comando**. Execute exatamente esse comando no computador, ajustando o prefixo do executável `adb` conforme indicado acima, se necessário.
6. Confirme que o Porter está em execução. Depois, você pode desconectar o cabo.

Se houver vários dispositivos conectados, insira `-s DEVICE_SERIAL` logo após `adb` no comando exibido. Use o número de série mostrado por `adb devices` para o dispositivo que executa o Porter.

Obtenha um novo comando no Porter após atualizá-lo ou reinstalá-lo. O caminho pode mudar. Não use um comando copiado do Shizuku ou de outra instalação.

## Root
{: #root }

Este método é para dispositivos que já têm acesso root funcionando. Instalar o Porter não faz root no dispositivo.

1. Abra o Porter e toque em **Iniciar** na seção de inicialização com root.
2. Aprove a solicitação do Porter no gerenciador de root.
3. Confirme que o Porter está em execução e mostra root como modo de inicialização.

Pare o serviço atual do Porter antes de alternar entre root e depuração.

## Autorizar um app
{: #allow-an-app }

Abra o app desejado, ative sua integração com Porter ou Shizuku e aprove a solicitação de acesso do Porter. Autorize apenas apps confiáveis: eles podem realizar tarefas com o acesso de depuração ou root do Porter.

Para remover o acesso, toque em **Aplicativos** no Porter e desative a autorização do app. Porter e Shizuku mantêm autorizações separadas.

Para pausar o acesso de todos os apps, desative **Permitir acesso dos apps** no topo dessa tela. As autorizações individuais são preservadas. Ative novamente para retomar o acesso. Comandos shell já iniciados podem continuar durante a pausa.

Se o app tiver um seletor de serviço, escolha Porter. Siga as instruções do próprio app. Se a mudança exigir reiniciar o app, use **Forçar parada** nas configurações do Android e abra-o novamente.

## Parar o Porter
{: #stop-porter }

Toque no cartão que indica que o Porter está em execução e escolha **Parar o Porter**. Os apps conectados perdem o acesso até você iniciar o Porter novamente.

## Iniciar e parar a partir de outros apps
{: #start-and-stop-from-other-apps }

Apps de automação podem iniciar e parar o Porter enviando um broadcast. Abra **Configurações**, **Controle o Porter com apps de automação** no Porter para ver os valores a usar:

- Ação: `eu.darken.porter.START` ou `eu.darken.porter.STOP`
- Pacote: `eu.darken.porter`
- Destino: Broadcast Receiver
- Extra: uma string chamada `auth` que contém o token mostrado no Porter

Por exemplo, a partir de um computador:

```sh
adb shell am broadcast -a eu.darken.porter.START -p eu.darken.porter --es auth YOUR_TOKEN
```

O Porter ignora broadcasts sem o token correto. Um token errado mostra uma notificação; um broadcast sem o extra `auth`, ou com ele vazio, é ignorado sem notificação. Qualquer app que conheça o token pode iniciar ou parar o Porter, então mantenha-o em sigilo. **Gerar novo token?** substitui o token; depois, atualize suas automações.

Iniciar dessa forma funciona como **Iniciar na inicialização** em **Configurações**, **Inicialização**: com root, se da última vez você iniciou o Porter com root; caso contrário, por depuração. Se o dispositivo já aceita ADB por uma porta TCP, por exemplo depois que [**Manter o ADB por TCP até reiniciar**](#wireless-debugging) fez a mudança, o Porter usa essa porta; isso não exige Wi-Fi e também funciona antes do Android 11, inclusive em Android TVs mais antigas. Caso contrário, é preciso Android 11 ou mais recente, Wi-Fi e o Porter pareado pela depuração por Wi-Fi, mesmo que você normalmente inicie o Porter pelo computador. Inicie o Porter com sucesso uma vez por conta própria antes de depender da automação. Inicializações por automação não fazem nada em um usuário secundário do Android.

## Atualizar o Porter
{: #update-porter }

Instale o APK mais recente sobre o app existente e inicie o Porter novamente. Se usar o Porter Compatibility, atualize-o com a mesma versão. O Android exige assinaturas correspondentes para atualizações; consulte [problemas de instalação](/troubleshooting#android-wont-install-an-apk) se houver recusa.
