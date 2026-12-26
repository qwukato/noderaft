; Noderaft for Windows: a light, Material-styled installer and uninstaller (Inno Setup 6).
; Built by CI from the app image made by `createDistributable`. APP_VERSION comes from the environment.

#define AppVer GetEnv("APP_VERSION")
#if AppVer == ""
  #define AppVer "1.0.0"
#endif

[Setup]
AppId={{9B7E3A52-4C1D-4E8B-A6F2-6E0D2B7C1A10}
AppName=Noderaft
AppVersion={#AppVer}
AppVerName=Noderaft {#AppVer}
AppPublisher=Noderaft
AppPublisherURL=https://t.me/noderaft
AppSupportURL=https://github.com/qwukato/noderaft/issues
AppUpdatesURL=https://github.com/qwukato/noderaft/releases
AppCopyright=Copyright (C) 2026 qwukato · GPL-3.0
VersionInfoVersion={#AppVer}
VersionInfoDescription=Noderaft setup
DefaultDirName={autopf}\Noderaft
DefaultGroupName=Noderaft
DisableProgramGroupPage=yes
DisableDirPage=yes
DisableReadyPage=yes
DisableWelcomePage=no
UsePreviousTasks=yes
; Just for the current user: no UAC prompt and no extra "for all users?" window
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=..\out
OutputBaseFilename=noderaft-setup
LicenseFile=..\LICENSE
SetupIconFile=..\composeApp\icons\noderaft.ico
UninstallDisplayIcon={app}\Noderaft.exe
UninstallDisplayName=Noderaft
UninstallFilesDir={app}\uninstall
WizardStyle=modern
WizardSizePercent=110
WizardImageFile=wizard.bmp,wizard-2x.bmp
WizardImageStretch=yes
Compression=lzma2/ultra64
SolidCompression=yes
CloseApplications=force
RestartApplications=no
ChangesAssociations=yes
ShowLanguageDialog=no

[Languages]
Name: "english"; MessagesFile: "compiler:Default.isl"
Name: "russian"; MessagesFile: "compiler:Languages\Russian.isl"

[Messages]
english.WelcomeLabel1=Noderaft
russian.WelcomeLabel1=Noderaft
english.WelcomeLabel2=Design interfaces on your phone, finish them on your desktop.%n%n•  Figma-style shortcuts and right-click menus%n•  Designs move between phone and computer over Wi-Fi%n•  Updates install by themselves%n%nVersion [ver] · installs just for you, no administrator needed.
russian.WelcomeLabel2=Рисуйте интерфейсы на телефоне, доделывайте на компьютере.%n%n•  Горячие клавиши и правая кнопка мыши как в Figma%n•  Дизайны переходят между телефоном и компьютером по Wi-Fi%n•  Обновления ставятся сами%n%nВерсия [ver] · ставится только для вас, без прав администратора.
english.WizardSelectTasks=Almost there
russian.WizardSelectTasks=Почти готово
english.SelectTasksDesc=A couple of options, then Install.
russian.SelectTasksDesc=Пара настроек — и можно устанавливать.
english.SelectTasksLabel2=
russian.SelectTasksLabel2=
english.WizardInstalling=Installing Noderaft
russian.WizardInstalling=Устанавливаем Noderaft
english.InstallingLabel=This takes a few seconds.
russian.InstallingLabel=Это займёт несколько секунд.
english.FinishedHeadingLabel=All set
russian.FinishedHeadingLabel=Готово
english.FinishedLabel=Noderaft is installed — it's in the Start menu and on your desktop.%n%nTip: open Phone ⇄ Computer on both devices to move designs over Wi-Fi.
russian.FinishedLabel=Noderaft установлен — он в меню «Пуск» и на рабочем столе.%n%nСовет: откройте «Телефон ⇄ Компьютер» на обоих устройствах, чтобы переносить дизайны по Wi-Fi.
english.ConfirmUninstall=Remove Noderaft from this computer?
russian.ConfirmUninstall=Удалить Noderaft с этого компьютера?
english.UninstallStatusLabel=Removing Noderaft…
russian.UninstallStatusLabel=Удаляем Noderaft…
english.UninstalledAll=Noderaft has been removed. Thanks for trying it!
russian.UninstalledAll=Noderaft удалён. Спасибо, что попробовали!

[CustomMessages]
english.AssocTask=Open .noderaft files in Noderaft (double click a design sent from your phone)
russian.AssocTask=Открывать файлы .noderaft в Noderaft (двойной клик по дизайну с телефона)
english.Integration=Files:
russian.Integration=Файлы:
english.DesignFile=Noderaft design
russian.DesignFile=Дизайн Noderaft
english.KeepTitle=Keep your designs?
russian.KeepTitle=Оставить ваши дизайны?
english.KeepText=Your designs, styles and settings can stay on this computer — they'll be back if you install Noderaft again.
russian.KeepText=Дизайны, стили и настройки могут остаться на компьютере — они вернутся, если снова установить Noderaft.
english.KeepButton=Keep them
russian.KeepButton=Оставить
english.DeleteButton=Delete everything
russian.DeleteButton=Удалить всё

[Tasks]
Name: "desktopicon"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"
Name: "assoc"; Description: "{cm:AssocTask}"; GroupDescription: "{cm:Integration}"

[Registry]
Root: HKA; Subkey: "Software\Classes\.noderaft"; ValueType: string; ValueName: ""; ValueData: "Noderaft.Design"; Flags: uninsdeletevalue; Tasks: assoc
Root: HKA; Subkey: "Software\Classes\.noderaft"; ValueType: string; ValueName: "Content Type"; ValueData: "application/x-noderaft"; Flags: uninsdeletevalue; Tasks: assoc
Root: HKA; Subkey: "Software\Classes\Noderaft.Design"; ValueType: string; ValueName: ""; ValueData: "{cm:DesignFile}"; Flags: uninsdeletekey; Tasks: assoc
Root: HKA; Subkey: "Software\Classes\Noderaft.Design\DefaultIcon"; ValueType: string; ValueName: ""; ValueData: "{app}\Noderaft.exe,0"; Tasks: assoc
Root: HKA; Subkey: "Software\Classes\Noderaft.Design\shell\open\command"; ValueType: string; ValueName: ""; ValueData: """{app}\Noderaft.exe"" ""%1"""; Tasks: assoc
; (Figma's own files: offered in "Open with", their usual program stays)
Root: HKA; Subkey: "Software\Classes\.fig\OpenWithProgids"; ValueType: none; ValueName: "Noderaft.Design"; Flags: uninsdeletevalue; Tasks: assoc

[Files]
Source: "..\composeApp\build\compose\binaries\main\app\Noderaft\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
Source: "..\LICENSE"; DestDir: "{app}"; DestName: "LICENSE.txt"; Flags: ignoreversion
Source: "..\NOTICE.md"; DestDir: "{app}"; DestName: "NOTICE.txt"; Flags: ignoreversion
Source: "..\THIRD_PARTY_NOTICES.md"; DestDir: "{app}"; DestName: "THIRD_PARTY_NOTICES.txt"; Flags: ignoreversion

[Icons]
Name: "{autoprograms}\Noderaft"; Filename: "{app}\Noderaft.exe"
Name: "{autodesktop}\Noderaft"; Filename: "{app}\Noderaft.exe"; Tasks: desktopicon

[Run]
Filename: "{app}\Noderaft.exe"; Description: "{cm:LaunchProgram,Noderaft}"; Flags: nowait postinstall skipifsilent
; In-app updates run the setup silently with /RELAUNCH=1: open the new version straight away
Filename: "{app}\Noderaft.exe"; Flags: nowait; Check: ShouldRelaunch

[Code]
const
  { Material 3 lavender (TColor is $BBGGRR) }
  ColSurface = $FFF7FE;      { #FEF7FF }
  ColPrimary = $A45067;      { #6750A4 }
  ColOnSurface = $221B1D;    { #1D1B22 }
  ColVariant = $564549;      { #49454F }

function ShouldRelaunch: Boolean;
begin
  Result := ExpandConstant('{param:RELAUNCH|0}') = '1';
end;

{ The header without the small picture: one calm strip with the page title }
procedure StyleHeader(Panel: TPanel; Img: TBitmapImage; Name, Desc: TNewStaticText);
begin
  Panel.Color := ColSurface;
  Img.Visible := False;
  Name.Font.Color := ColOnSurface;
  Name.Width := Panel.Width - Name.Left - ScaleX(24);
  Desc.Font.Color := ColVariant;
  Desc.Width := Panel.Width - Desc.Left - ScaleX(24);
end;

procedure InitializeWizard;
begin
  WizardForm.Color := ColSurface;
  WizardForm.WelcomePage.Color := ColSurface;
  WizardForm.InnerPage.Color := ColSurface;
  WizardForm.FinishedPage.Color := ColSurface;
  WizardForm.Bevel.Visible := False;
  WizardForm.Bevel1.Visible := False;
  StyleHeader(WizardForm.MainPanel, WizardForm.WizardSmallBitmapImage, WizardForm.PageNameLabel, WizardForm.PageDescriptionLabel);
  WizardForm.TasksList.Color := ColSurface;
  WizardForm.RunList.Color := ColSurface;
  WizardForm.WelcomeLabel1.Font.Color := ColPrimary;
  WizardForm.WelcomeLabel2.Font.Color := ColOnSurface;
  WizardForm.FinishedHeadingLabel.Font.Color := ColPrimary;
  WizardForm.FinishedLabel.Font.Color := ColOnSurface;
end;

{ Big titles get room to breathe: the text under them moves down instead of being cut off }
procedure BigTitle(Title, Body: TNewStaticText; Below: TControl);
var
  Shift: Integer;
begin
  Title.Font.Size := 20;
  Title.Font.Style := [fsBold];
  Title.WordWrap := True;
  Title.Height := ScaleY(44);
  Shift := (Title.Top + Title.Height + ScaleY(12)) - Body.Top;
  if Shift > 0 then
  begin
    Body.Top := Body.Top + Shift;
    if Below <> nil then Below.Top := Below.Top + Shift;
  end;
end;

procedure CurPageChanged(CurPageID: Integer);
begin
  if CurPageID = wpWelcome then
  begin
    BigTitle(WizardForm.WelcomeLabel1, WizardForm.WelcomeLabel2, nil);
    WizardForm.WelcomeLabel2.Height := WizardForm.WelcomePage.Height - WizardForm.WelcomeLabel2.Top - ScaleY(12);
  end
  else if CurPageID = wpSelectTasks then
    WizardForm.NextButton.Caption := SetupMessage(msgButtonInstall)
  else if CurPageID = wpFinished then
    BigTitle(WizardForm.FinishedHeadingLabel, WizardForm.FinishedLabel, WizardForm.RunList);
end;

{ Earlier versions came as an .msi (named Makeit or Noderaft): remove it out of sight so there is only one Noderaft }
procedure RemoveOldMsi(Root: Integer; Key: String);
var
  Names: TArrayOfString;
  I, Code: Integer;
  DisplayName, Uninst: String;
begin
  if RegGetSubkeyNames(Root, Key, Names) then
    for I := 0 to GetArrayLength(Names) - 1 do
      if RegQueryStringValue(Root, Key + '\' + Names[I], 'DisplayName', DisplayName) and
         RegQueryStringValue(Root, Key + '\' + Names[I], 'UninstallString', Uninst) then
        if ((CompareText(DisplayName, 'Noderaft') = 0) or (CompareText(DisplayName, 'Makeit') = 0)) and
           (Pos('msiexec', Lowercase(Uninst)) > 0) then
        begin
          if not Exec('msiexec.exe', '/x ' + Names[I] + ' /qn /norestart', '', SW_HIDE, ewWaitUntilTerminated, Code) or (Code <> 0) then
            { Installed for all users: needs one admin confirmation, still without an extra window }
            ShellExec('runas', 'msiexec.exe', '/x ' + Names[I] + ' /qn /norestart', '', SW_HIDE, ewWaitUntilTerminated, Code);
        end;
end;

procedure CurStepChanged(CurStep: TSetupStep);
begin
  if CurStep = ssInstall then
  begin
    RemoveOldMsi(HKCU, 'Software\Microsoft\Windows\CurrentVersion\Uninstall');
    RemoveOldMsi(HKLM, 'Software\Microsoft\Windows\CurrentVersion\Uninstall');
  end;
end;

procedure InitializeUninstallProgressForm;
begin
  UninstallProgressForm.Color := ColSurface;
  UninstallProgressForm.InnerPage.Color := ColSurface;
  UninstallProgressForm.Bevel.Visible := False;
  UninstallProgressForm.Bevel1.Visible := False;
  StyleHeader(UninstallProgressForm.MainPanel, UninstallProgressForm.WizardSmallBitmapImage, UninstallProgressForm.PageNameLabel, UninstallProgressForm.PageDescriptionLabel);
end;

procedure CurUninstallStepChanged(CurUninstallStep: TUninstallStep);
var
  Dir: String;
begin
  if (CurUninstallStep = usPostUninstall) and not UninstallSilent then
  begin
    Dir := ExpandConstant('{userappdata}\Makeit');
    if DirExists(Dir) then
      if TaskDialogMsgBox(CustomMessage('KeepTitle'), CustomMessage('KeepText'), mbConfirmation, MB_YESNO, [CustomMessage('KeepButton'), CustomMessage('DeleteButton')], 0) = IDNO then
        DelTree(Dir, True, True, True);
  end;
end;
