; Instalador personalizado de NEXUS Desktop (VirtualBox Edition)
; Créditos: NEXUS Ecosystem (anyelo888ra-ux) + Oracle VirtualBox
; Compatible con electron-builder 25.x (assistedInstaller.nsh)

!macro customHeader
  BrandingText "NEXUS Desktop · Oracle VirtualBox Edition · anyelo888ra-ux"
  ShowInstDetails show
!macroend

!macro preInit
  ; Textos personalizados en español para las páginas MUI2 de bienvenida y finalización
  !ifndef MUI_WELCOMEPAGE_TITLE
    !define MUI_WELCOMEPAGE_TITLE "Instalador de NEXUS Desktop"
  !endif
  !ifndef MUI_WELCOMEPAGE_TEXT
    !define MUI_WELCOMEPAGE_TEXT "Este asistente instalará NEXUS Desktop (VirtualBox Edition) en tu equipo.$\r$\n$\r$\n• Motor exclusivo Oracle VirtualBox con descarga oficial SHA-256$\r$\n• Asistente integrado para instalar Android y NEXUS Launcher (Root)$\r$\n• Snapshots, diagnósticos y créditos oficiales$\r$\n$\r$\nPulsa Siguiente para continuar."
  !endif
  !ifndef MUI_FINISHPAGE_TITLE
    !define MUI_FINISHPAGE_TITLE "NEXUS Desktop está listo"
  !endif
  !ifndef MUI_FINISHPAGE_TEXT
    !define MUI_FINISHPAGE_TEXT "La instalación finalizó correctamente.$\r$\n$\r$\nAl iniciar NEXUS Desktop se abrirá el Asistente NEXUS para comprobar o instalar Oracle VirtualBox (virtualbox.org/wiki/Downloads) y crear tu máquina virtual Android."
  !endif
  !ifndef MUI_FINISHPAGE_LINK
    !define MUI_FINISHPAGE_LINK "Ver release v2.0.0-dev.2 en GitHub"
  !endif
  !ifndef MUI_FINISHPAGE_LINK_LOCATION
    !define MUI_FINISHPAGE_LINK_LOCATION "https://github.com/anyelo888ra-ux/NEXUS-Launcher/releases/tag/v2.0.0-dev.2"
  !endif
!macroend

!macro customInstall
  DetailPrint "Configurando NEXUS Desktop (Oracle VirtualBox Edition)..."
  WriteRegStr HKCU "Software\NEXUSDesktop" "InstallDir" "$INSTDIR"
  WriteRegStr HKCU "Software\NEXUSDesktop" "Hypervisor" "Oracle VirtualBox"
  WriteRegStr HKCU "Software\NEXUSDesktop" "ReleaseRef" "v2.0.0-dev.2"

  ; Verificar si Oracle VirtualBox ya está instalado (informativo, sin forzar descargas aquí)
  IfFileExists "$PROGRAMFILES64\Oracle\VirtualBox\VBoxManage.exe" vbox_ok vbox_missing
  vbox_ok:
    DetailPrint "Oracle VirtualBox detectado correctamente."
    Goto vbox_done
  vbox_missing:
    DetailPrint "Oracle VirtualBox no detectado: podrás instalarlo desde el Asistente NEXUS al abrir la app."
  vbox_done:
!macroend

!macro customUnInstall
  DeleteRegKey HKCU "Software\NEXUSDesktop"
!macroend
