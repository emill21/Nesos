@file:Suppress("DEPRECATION")

package com.emill21.nesos

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.material.icons.Icons
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.graphics.vector.VectorGroup
import androidx.compose.ui.graphics.vector.VectorPath
import androidx.compose.material.icons.rounded.FlashOn as FlashOnR
import androidx.compose.material.icons.outlined.FlashOn as FlashOnO
import androidx.compose.material.icons.sharp.FlashOn as FlashOnS
import androidx.compose.material.icons.rounded.BatteryChargingFull as BatteryChargingFullR
import androidx.compose.material.icons.outlined.BatteryChargingFull as BatteryChargingFullO
import androidx.compose.material.icons.sharp.BatteryChargingFull as BatteryChargingFullS
import androidx.compose.material.icons.rounded.BatteryFull as BatteryFullR
import androidx.compose.material.icons.outlined.BatteryFull as BatteryFullO
import androidx.compose.material.icons.sharp.BatteryFull as BatteryFullS
import androidx.compose.material.icons.rounded.BatteryAlert as BatteryAlertR
import androidx.compose.material.icons.outlined.BatteryAlert as BatteryAlertO
import androidx.compose.material.icons.sharp.BatteryAlert as BatteryAlertS
import androidx.compose.material.icons.rounded.BatterySaver as BatterySaverR
import androidx.compose.material.icons.outlined.BatterySaver as BatterySaverO
import androidx.compose.material.icons.sharp.BatterySaver as BatterySaverS
import androidx.compose.material.icons.rounded.BatteryStd as BatteryStdR
import androidx.compose.material.icons.outlined.BatteryStd as BatteryStdO
import androidx.compose.material.icons.sharp.BatteryStd as BatteryStdS
import androidx.compose.material.icons.rounded.Power as PowerR
import androidx.compose.material.icons.outlined.Power as PowerO
import androidx.compose.material.icons.sharp.Power as PowerS
import androidx.compose.material.icons.rounded.PowerSettingsNew as PowerSettingsNewR
import androidx.compose.material.icons.outlined.PowerSettingsNew as PowerSettingsNewO
import androidx.compose.material.icons.sharp.PowerSettingsNew as PowerSettingsNewS
import androidx.compose.material.icons.rounded.PowerOff as PowerOffR
import androidx.compose.material.icons.outlined.PowerOff as PowerOffO
import androidx.compose.material.icons.sharp.PowerOff as PowerOffS
import androidx.compose.material.icons.rounded.EvStation as EvStationR
import androidx.compose.material.icons.outlined.EvStation as EvStationO
import androidx.compose.material.icons.sharp.EvStation as EvStationS
import androidx.compose.material.icons.rounded.Wifi as WifiR
import androidx.compose.material.icons.outlined.Wifi as WifiO
import androidx.compose.material.icons.sharp.Wifi as WifiS
import androidx.compose.material.icons.rounded.WifiOff as WifiOffR
import androidx.compose.material.icons.outlined.WifiOff as WifiOffO
import androidx.compose.material.icons.sharp.WifiOff as WifiOffS
import androidx.compose.material.icons.rounded.WifiTethering as WifiTetheringR
import androidx.compose.material.icons.outlined.WifiTethering as WifiTetheringO
import androidx.compose.material.icons.sharp.WifiTethering as WifiTetheringS
import androidx.compose.material.icons.rounded.PortableWifiOff as PortableWifiOffR
import androidx.compose.material.icons.outlined.PortableWifiOff as PortableWifiOffO
import androidx.compose.material.icons.sharp.PortableWifiOff as PortableWifiOffS
import androidx.compose.material.icons.rounded.VpnKey as VpnKeyR
import androidx.compose.material.icons.outlined.VpnKey as VpnKeyO
import androidx.compose.material.icons.sharp.VpnKey as VpnKeyS
import androidx.compose.material.icons.rounded.VpnLock as VpnLockR
import androidx.compose.material.icons.outlined.VpnLock as VpnLockO
import androidx.compose.material.icons.sharp.VpnLock as VpnLockS
import androidx.compose.material.icons.rounded.SignalCellularAlt as SignalCellularAltR
import androidx.compose.material.icons.outlined.SignalCellularAlt as SignalCellularAltO
import androidx.compose.material.icons.sharp.SignalCellularAlt as SignalCellularAltS
import androidx.compose.material.icons.rounded.Bluetooth as BluetoothR
import androidx.compose.material.icons.outlined.Bluetooth as BluetoothO
import androidx.compose.material.icons.sharp.Bluetooth as BluetoothS
import androidx.compose.material.icons.rounded.BluetoothDisabled as BluetoothDisabledR
import androidx.compose.material.icons.outlined.BluetoothDisabled as BluetoothDisabledO
import androidx.compose.material.icons.sharp.BluetoothDisabled as BluetoothDisabledS
import androidx.compose.material.icons.rounded.BluetoothConnected as BluetoothConnectedR
import androidx.compose.material.icons.outlined.BluetoothConnected as BluetoothConnectedO
import androidx.compose.material.icons.sharp.BluetoothConnected as BluetoothConnectedS
import androidx.compose.material.icons.rounded.Headphones as HeadphonesR
import androidx.compose.material.icons.outlined.Headphones as HeadphonesO
import androidx.compose.material.icons.sharp.Headphones as HeadphonesS
import androidx.compose.material.icons.rounded.Headset as HeadsetR
import androidx.compose.material.icons.outlined.Headset as HeadsetO
import androidx.compose.material.icons.sharp.Headset as HeadsetS
import androidx.compose.material.icons.rounded.HeadsetOff as HeadsetOffR
import androidx.compose.material.icons.outlined.HeadsetOff as HeadsetOffO
import androidx.compose.material.icons.sharp.HeadsetOff as HeadsetOffS
import androidx.compose.material.icons.rounded.AirplanemodeActive as AirplanemodeActiveR
import androidx.compose.material.icons.outlined.AirplanemodeActive as AirplanemodeActiveO
import androidx.compose.material.icons.sharp.AirplanemodeActive as AirplanemodeActiveS
import androidx.compose.material.icons.rounded.AirplanemodeInactive as AirplanemodeInactiveR
import androidx.compose.material.icons.outlined.AirplanemodeInactive as AirplanemodeInactiveO
import androidx.compose.material.icons.sharp.AirplanemodeInactive as AirplanemodeInactiveS
import androidx.compose.material.icons.rounded.LocationOn as LocationOnR
import androidx.compose.material.icons.outlined.LocationOn as LocationOnO
import androidx.compose.material.icons.sharp.LocationOn as LocationOnS
import androidx.compose.material.icons.rounded.LocationOff as LocationOffR
import androidx.compose.material.icons.outlined.LocationOff as LocationOffO
import androidx.compose.material.icons.sharp.LocationOff as LocationOffS
import androidx.compose.material.icons.rounded.NearMe as NearMeR
import androidx.compose.material.icons.outlined.NearMe as NearMeO
import androidx.compose.material.icons.sharp.NearMe as NearMeS
import androidx.compose.material.icons.rounded.Navigation as NavigationR
import androidx.compose.material.icons.outlined.Navigation as NavigationO
import androidx.compose.material.icons.sharp.Navigation as NavigationS
import androidx.compose.material.icons.rounded.Directions as DirectionsR
import androidx.compose.material.icons.outlined.Directions as DirectionsO
import androidx.compose.material.icons.sharp.Directions as DirectionsS
import androidx.compose.material.icons.rounded.Map as MapR
import androidx.compose.material.icons.outlined.Map as MapO
import androidx.compose.material.icons.sharp.Map as MapS
import androidx.compose.material.icons.rounded.DirectionsCar as DirectionsCarR
import androidx.compose.material.icons.outlined.DirectionsCar as DirectionsCarO
import androidx.compose.material.icons.sharp.DirectionsCar as DirectionsCarS
import androidx.compose.material.icons.rounded.WbSunny as WbSunnyR
import androidx.compose.material.icons.outlined.WbSunny as WbSunnyO
import androidx.compose.material.icons.sharp.WbSunny as WbSunnyS
import androidx.compose.material.icons.rounded.DarkMode as DarkModeR
import androidx.compose.material.icons.outlined.DarkMode as DarkModeO
import androidx.compose.material.icons.sharp.DarkMode as DarkModeS
import androidx.compose.material.icons.rounded.LightMode as LightModeR
import androidx.compose.material.icons.outlined.LightMode as LightModeO
import androidx.compose.material.icons.sharp.LightMode as LightModeS
import androidx.compose.material.icons.rounded.Brightness4 as Brightness4R
import androidx.compose.material.icons.outlined.Brightness4 as Brightness4O
import androidx.compose.material.icons.sharp.Brightness4 as Brightness4S
import androidx.compose.material.icons.rounded.BrightnessAuto as BrightnessAutoR
import androidx.compose.material.icons.outlined.BrightnessAuto as BrightnessAutoO
import androidx.compose.material.icons.sharp.BrightnessAuto as BrightnessAutoS
import androidx.compose.material.icons.rounded.Brightness7 as Brightness7R
import androidx.compose.material.icons.outlined.Brightness7 as Brightness7O
import androidx.compose.material.icons.sharp.Brightness7 as Brightness7S
import androidx.compose.material.icons.rounded.ScreenRotation as ScreenRotationR
import androidx.compose.material.icons.outlined.ScreenRotation as ScreenRotationO
import androidx.compose.material.icons.sharp.ScreenRotation as ScreenRotationS
import androidx.compose.material.icons.rounded.ScreenLockRotation as ScreenLockRotationR
import androidx.compose.material.icons.outlined.ScreenLockRotation as ScreenLockRotationO
import androidx.compose.material.icons.sharp.ScreenLockRotation as ScreenLockRotationS
import androidx.compose.material.icons.rounded.Usb as UsbR
import androidx.compose.material.icons.outlined.Usb as UsbO
import androidx.compose.material.icons.sharp.Usb as UsbS
import androidx.compose.material.icons.rounded.Eject as EjectR
import androidx.compose.material.icons.outlined.Eject as EjectO
import androidx.compose.material.icons.sharp.Eject as EjectS
import androidx.compose.material.icons.rounded.SdCard as SdCardR
import androidx.compose.material.icons.outlined.SdCard as SdCardO
import androidx.compose.material.icons.sharp.SdCard as SdCardS
import androidx.compose.material.icons.rounded.Storage as StorageR
import androidx.compose.material.icons.outlined.Storage as StorageO
import androidx.compose.material.icons.sharp.Storage as StorageS
import androidx.compose.material.icons.rounded.Lock as LockR
import androidx.compose.material.icons.outlined.Lock as LockO
import androidx.compose.material.icons.sharp.Lock as LockS
import androidx.compose.material.icons.rounded.LockOpen as LockOpenR
import androidx.compose.material.icons.outlined.LockOpen as LockOpenO
import androidx.compose.material.icons.sharp.LockOpen as LockOpenS
import androidx.compose.material.icons.rounded.Fingerprint as FingerprintR
import androidx.compose.material.icons.outlined.Fingerprint as FingerprintO
import androidx.compose.material.icons.sharp.Fingerprint as FingerprintS
import androidx.compose.material.icons.rounded.Face as FaceR
import androidx.compose.material.icons.outlined.Face as FaceO
import androidx.compose.material.icons.sharp.Face as FaceS
import androidx.compose.material.icons.rounded.Security as SecurityR
import androidx.compose.material.icons.outlined.Security as SecurityO
import androidx.compose.material.icons.sharp.Security as SecurityS
import androidx.compose.material.icons.rounded.Notifications as NotificationsR
import androidx.compose.material.icons.outlined.Notifications as NotificationsO
import androidx.compose.material.icons.sharp.Notifications as NotificationsS
import androidx.compose.material.icons.rounded.NotificationsOff as NotificationsOffR
import androidx.compose.material.icons.outlined.NotificationsOff as NotificationsOffO
import androidx.compose.material.icons.sharp.NotificationsOff as NotificationsOffS
import androidx.compose.material.icons.rounded.NotificationsActive as NotificationsActiveR
import androidx.compose.material.icons.outlined.NotificationsActive as NotificationsActiveO
import androidx.compose.material.icons.sharp.NotificationsActive as NotificationsActiveS
import androidx.compose.material.icons.rounded.Vibration as VibrationR
import androidx.compose.material.icons.outlined.Vibration as VibrationO
import androidx.compose.material.icons.sharp.Vibration as VibrationS
import androidx.compose.material.icons.rounded.DoNotDisturbOn as DoNotDisturbOnR
import androidx.compose.material.icons.outlined.DoNotDisturbOn as DoNotDisturbOnO
import androidx.compose.material.icons.sharp.DoNotDisturbOn as DoNotDisturbOnS
import androidx.compose.material.icons.rounded.DoNotDisturbOff as DoNotDisturbOffR
import androidx.compose.material.icons.outlined.DoNotDisturbOff as DoNotDisturbOffO
import androidx.compose.material.icons.sharp.DoNotDisturbOff as DoNotDisturbOffS
import androidx.compose.material.icons.rounded.VolumeUp as VolumeUpR
import androidx.compose.material.icons.outlined.VolumeUp as VolumeUpO
import androidx.compose.material.icons.sharp.VolumeUp as VolumeUpS
import androidx.compose.material.icons.rounded.VolumeDown as VolumeDownR
import androidx.compose.material.icons.outlined.VolumeDown as VolumeDownO
import androidx.compose.material.icons.sharp.VolumeDown as VolumeDownS
import androidx.compose.material.icons.rounded.VolumeOff as VolumeOffR
import androidx.compose.material.icons.outlined.VolumeOff as VolumeOffO
import androidx.compose.material.icons.sharp.VolumeOff as VolumeOffS
import androidx.compose.material.icons.rounded.Mic as MicR
import androidx.compose.material.icons.outlined.Mic as MicO
import androidx.compose.material.icons.sharp.Mic as MicS
import androidx.compose.material.icons.rounded.MicOff as MicOffR
import androidx.compose.material.icons.outlined.MicOff as MicOffO
import androidx.compose.material.icons.sharp.MicOff as MicOffS
import androidx.compose.material.icons.rounded.MusicNote as MusicNoteR
import androidx.compose.material.icons.outlined.MusicNote as MusicNoteO
import androidx.compose.material.icons.sharp.MusicNote as MusicNoteS
import androidx.compose.material.icons.rounded.GraphicEq as GraphicEqR
import androidx.compose.material.icons.outlined.GraphicEq as GraphicEqO
import androidx.compose.material.icons.sharp.GraphicEq as GraphicEqS
import androidx.compose.material.icons.rounded.Equalizer as EqualizerR
import androidx.compose.material.icons.outlined.Equalizer as EqualizerO
import androidx.compose.material.icons.sharp.Equalizer as EqualizerS
import androidx.compose.material.icons.rounded.Album as AlbumR
import androidx.compose.material.icons.outlined.Album as AlbumO
import androidx.compose.material.icons.sharp.Album as AlbumS
import androidx.compose.material.icons.rounded.PlayArrow as PlayArrowR
import androidx.compose.material.icons.outlined.PlayArrow as PlayArrowO
import androidx.compose.material.icons.sharp.PlayArrow as PlayArrowS
import androidx.compose.material.icons.rounded.PlayCircleFilled as PlayCircleFilledR
import androidx.compose.material.icons.outlined.PlayCircleFilled as PlayCircleFilledO
import androidx.compose.material.icons.sharp.PlayCircleFilled as PlayCircleFilledS
import androidx.compose.material.icons.rounded.Pause as PauseR
import androidx.compose.material.icons.outlined.Pause as PauseO
import androidx.compose.material.icons.sharp.Pause as PauseS
import androidx.compose.material.icons.rounded.Highlight as HighlightR
import androidx.compose.material.icons.outlined.Highlight as HighlightO
import androidx.compose.material.icons.sharp.Highlight as HighlightS
import androidx.compose.material.icons.rounded.FlashOff as FlashOffR
import androidx.compose.material.icons.outlined.FlashOff as FlashOffO
import androidx.compose.material.icons.sharp.FlashOff as FlashOffS
import androidx.compose.material.icons.rounded.Speed as SpeedR
import androidx.compose.material.icons.outlined.Speed as SpeedO
import androidx.compose.material.icons.sharp.Speed as SpeedS
import androidx.compose.material.icons.rounded.DataUsage as DataUsageR
import androidx.compose.material.icons.outlined.DataUsage as DataUsageO
import androidx.compose.material.icons.sharp.DataUsage as DataUsageS
import androidx.compose.material.icons.rounded.FileDownload as FileDownloadR
import androidx.compose.material.icons.outlined.FileDownload as FileDownloadO
import androidx.compose.material.icons.sharp.FileDownload as FileDownloadS
import androidx.compose.material.icons.rounded.CloudDownload as CloudDownloadR
import androidx.compose.material.icons.outlined.CloudDownload as CloudDownloadO
import androidx.compose.material.icons.sharp.CloudDownload as CloudDownloadS
import androidx.compose.material.icons.rounded.FileUpload as FileUploadR
import androidx.compose.material.icons.outlined.FileUpload as FileUploadO
import androidx.compose.material.icons.sharp.FileUpload as FileUploadS
import androidx.compose.material.icons.rounded.Sync as SyncR
import androidx.compose.material.icons.outlined.Sync as SyncO
import androidx.compose.material.icons.sharp.Sync as SyncS
import androidx.compose.material.icons.rounded.Timer as TimerR
import androidx.compose.material.icons.outlined.Timer as TimerO
import androidx.compose.material.icons.sharp.Timer as TimerS
import androidx.compose.material.icons.rounded.Alarm as AlarmR
import androidx.compose.material.icons.outlined.Alarm as AlarmO
import androidx.compose.material.icons.sharp.Alarm as AlarmS
import androidx.compose.material.icons.rounded.HourglassEmpty as HourglassEmptyR
import androidx.compose.material.icons.outlined.HourglassEmpty as HourglassEmptyO
import androidx.compose.material.icons.sharp.HourglassEmpty as HourglassEmptyS
import androidx.compose.material.icons.rounded.Event as EventR
import androidx.compose.material.icons.outlined.Event as EventO
import androidx.compose.material.icons.sharp.Event as EventS
import androidx.compose.material.icons.rounded.Call as CallR
import androidx.compose.material.icons.outlined.Call as CallO
import androidx.compose.material.icons.sharp.Call as CallS
import androidx.compose.material.icons.rounded.CallEnd as CallEndR
import androidx.compose.material.icons.outlined.CallEnd as CallEndO
import androidx.compose.material.icons.sharp.CallEnd as CallEndS
import androidx.compose.material.icons.rounded.PhoneInTalk as PhoneInTalkR
import androidx.compose.material.icons.outlined.PhoneInTalk as PhoneInTalkO
import androidx.compose.material.icons.sharp.PhoneInTalk as PhoneInTalkS
import androidx.compose.material.icons.rounded.FiberManualRecord as FiberManualRecordR
import androidx.compose.material.icons.outlined.FiberManualRecord as FiberManualRecordO
import androidx.compose.material.icons.sharp.FiberManualRecord as FiberManualRecordS
import androidx.compose.material.icons.rounded.RadioButtonChecked as RadioButtonCheckedR
import androidx.compose.material.icons.outlined.RadioButtonChecked as RadioButtonCheckedO
import androidx.compose.material.icons.sharp.RadioButtonChecked as RadioButtonCheckedS
import androidx.compose.material.icons.rounded.Videocam as VideocamR
import androidx.compose.material.icons.outlined.Videocam as VideocamO
import androidx.compose.material.icons.sharp.Videocam as VideocamS
import androidx.compose.material.icons.rounded.PhotoCamera as PhotoCameraR
import androidx.compose.material.icons.outlined.PhotoCamera as PhotoCameraO
import androidx.compose.material.icons.sharp.PhotoCamera as PhotoCameraS
import androidx.compose.material.icons.rounded.Cast as CastR
import androidx.compose.material.icons.outlined.Cast as CastO
import androidx.compose.material.icons.sharp.Cast as CastS
import androidx.compose.material.icons.rounded.Watch as WatchR
import androidx.compose.material.icons.outlined.Watch as WatchO
import androidx.compose.material.icons.sharp.Watch as WatchS
import androidx.compose.material.icons.rounded.Smartphone as SmartphoneR
import androidx.compose.material.icons.outlined.Smartphone as SmartphoneO
import androidx.compose.material.icons.sharp.Smartphone as SmartphoneS
import androidx.compose.material.icons.rounded.Laptop as LaptopR
import androidx.compose.material.icons.outlined.Laptop as LaptopO
import androidx.compose.material.icons.sharp.Laptop as LaptopS
import androidx.compose.material.icons.rounded.Description as DescriptionR
import androidx.compose.material.icons.outlined.Description as DescriptionO
import androidx.compose.material.icons.sharp.Description as DescriptionS
import androidx.compose.material.icons.rounded.Edit as EditR
import androidx.compose.material.icons.outlined.Edit as EditO
import androidx.compose.material.icons.sharp.Edit as EditS
import androidx.compose.material.icons.rounded.Keyboard as KeyboardR
import androidx.compose.material.icons.outlined.Keyboard as KeyboardO
import androidx.compose.material.icons.sharp.Keyboard as KeyboardS
import androidx.compose.material.icons.rounded.Email as EmailR
import androidx.compose.material.icons.outlined.Email as EmailO
import androidx.compose.material.icons.sharp.Email as EmailS
import androidx.compose.material.icons.rounded.Home as HomeR
import androidx.compose.material.icons.outlined.Home as HomeO
import androidx.compose.material.icons.sharp.Home as HomeS
import androidx.compose.material.icons.rounded.Work as WorkR
import androidx.compose.material.icons.outlined.Work as WorkO
import androidx.compose.material.icons.sharp.Work as WorkS
import androidx.compose.material.icons.rounded.Settings as SettingsR
import androidx.compose.material.icons.outlined.Settings as SettingsO
import androidx.compose.material.icons.sharp.Settings as SettingsS
import androidx.compose.material.icons.rounded.Language as LanguageR
import androidx.compose.material.icons.outlined.Language as LanguageO
import androidx.compose.material.icons.sharp.Language as LanguageS
import androidx.compose.material.icons.rounded.Cloud as CloudR
import androidx.compose.material.icons.outlined.Cloud as CloudO
import androidx.compose.material.icons.sharp.Cloud as CloudS
import androidx.compose.material.icons.rounded.BeachAccess as BeachAccessR
import androidx.compose.material.icons.outlined.BeachAccess as BeachAccessO
import androidx.compose.material.icons.sharp.BeachAccess as BeachAccessS
import androidx.compose.material.icons.rounded.AcUnit as AcUnitR
import androidx.compose.material.icons.outlined.AcUnit as AcUnitO
import androidx.compose.material.icons.sharp.AcUnit as AcUnitS
import androidx.compose.material.icons.rounded.Whatshot as WhatshotR
import androidx.compose.material.icons.outlined.Whatshot as WhatshotO
import androidx.compose.material.icons.sharp.Whatshot as WhatshotS
import androidx.compose.material.icons.rounded.Favorite as FavoriteR
import androidx.compose.material.icons.outlined.Favorite as FavoriteO
import androidx.compose.material.icons.sharp.Favorite as FavoriteS
import androidx.compose.material.icons.rounded.Star as StarR
import androidx.compose.material.icons.outlined.Star as StarO
import androidx.compose.material.icons.sharp.Star as StarS
import androidx.compose.material.icons.rounded.CheckCircle as CheckCircleR
import androidx.compose.material.icons.outlined.CheckCircle as CheckCircleO
import androidx.compose.material.icons.sharp.CheckCircle as CheckCircleS
import androidx.compose.material.icons.rounded.Info as InfoR
import androidx.compose.material.icons.outlined.Info as InfoO
import androidx.compose.material.icons.sharp.Info as InfoS
import androidx.compose.material.icons.rounded.Warning as WarningR
import androidx.compose.material.icons.outlined.Warning as WarningO
import androidx.compose.material.icons.sharp.Warning as WarningS
import androidx.compose.material.icons.rounded.Error as ErrorR
import androidx.compose.material.icons.outlined.Error as ErrorO
import androidx.compose.material.icons.sharp.Error as ErrorS
import androidx.compose.material.icons.rounded.EmojiEvents as EmojiEventsR
import androidx.compose.material.icons.outlined.EmojiEvents as EmojiEventsO
import androidx.compose.material.icons.sharp.EmojiEvents as EmojiEventsS
import androidx.compose.material.icons.rounded.CardGiftcard as CardGiftcardR
import androidx.compose.material.icons.outlined.CardGiftcard as CardGiftcardO
import androidx.compose.material.icons.sharp.CardGiftcard as CardGiftcardS
import androidx.compose.material.icons.rounded.Pets as PetsR
import androidx.compose.material.icons.outlined.Pets as PetsO
import androidx.compose.material.icons.sharp.Pets as PetsS
import androidx.compose.material.icons.rounded.LocalCafe as LocalCafeR
import androidx.compose.material.icons.outlined.LocalCafe as LocalCafeO
import androidx.compose.material.icons.sharp.LocalCafe as LocalCafeS
import androidx.compose.material.icons.rounded.Restaurant as RestaurantR
import androidx.compose.material.icons.outlined.Restaurant as RestaurantO
import androidx.compose.material.icons.sharp.Restaurant as RestaurantS
import androidx.compose.material.icons.rounded.ShoppingCart as ShoppingCartR
import androidx.compose.material.icons.outlined.ShoppingCart as ShoppingCartO
import androidx.compose.material.icons.sharp.ShoppingCart as ShoppingCartS

/**
 * The island's icons: Google's Material icons, drawn straight onto the island's canvas so
 * they stay sharp at any size. Each comes in Rounded (default), Outlined ("name@o") and
 * Sharp ("name@s").
 */
object Glyphs {
    class Icon(val key: String, val label: String, val rounded: ImageVector, val outlined: ImageVector, val sharp: ImageVector)

    private val icons: List<Icon> by lazy {
        listOf(
        Icon("bolt", "Bolt", Icons.Rounded.FlashOnR, Icons.Outlined.FlashOnO, Icons.Sharp.FlashOnS),
        Icon("charging", "Charging", Icons.Rounded.BatteryChargingFullR, Icons.Outlined.BatteryChargingFullO, Icons.Sharp.BatteryChargingFullS),
        Icon("battery", "Battery", Icons.Rounded.BatteryFullR, Icons.Outlined.BatteryFullO, Icons.Sharp.BatteryFullS),
        Icon("battery_alert", "Low", Icons.Rounded.BatteryAlertR, Icons.Outlined.BatteryAlertO, Icons.Sharp.BatteryAlertS),
        Icon("saver", "Saver", Icons.Rounded.BatterySaverR, Icons.Outlined.BatterySaverO, Icons.Sharp.BatterySaverS),
        Icon("battery_std", "Standard", Icons.Rounded.BatteryStdR, Icons.Outlined.BatteryStdO, Icons.Sharp.BatteryStdS),
        Icon("plug", "Plug", Icons.Rounded.PowerR, Icons.Outlined.PowerO, Icons.Sharp.PowerS),
        Icon("power", "Power", Icons.Rounded.PowerSettingsNewR, Icons.Outlined.PowerSettingsNewO, Icons.Sharp.PowerSettingsNewS),
        Icon("power_off", "Unplugged", Icons.Rounded.PowerOffR, Icons.Outlined.PowerOffO, Icons.Sharp.PowerOffS),
        Icon("ev", "Station", Icons.Rounded.EvStationR, Icons.Outlined.EvStationO, Icons.Sharp.EvStationS),
        Icon("wifi", "Wi-Fi", Icons.Rounded.WifiR, Icons.Outlined.WifiO, Icons.Sharp.WifiS),
        Icon("wifi_off", "No Wi-Fi", Icons.Rounded.WifiOffR, Icons.Outlined.WifiOffO, Icons.Sharp.WifiOffS),
        Icon("hotspot", "Hotspot", Icons.Rounded.WifiTetheringR, Icons.Outlined.WifiTetheringO, Icons.Sharp.WifiTetheringS),
        Icon("hotspot_off", "Hotspot off", Icons.Rounded.PortableWifiOffR, Icons.Outlined.PortableWifiOffO, Icons.Sharp.PortableWifiOffS),
        Icon("vpn", "Key", Icons.Rounded.VpnKeyR, Icons.Outlined.VpnKeyO, Icons.Sharp.VpnKeyS),
        Icon("vpn_lock", "VPN lock", Icons.Rounded.VpnLockR, Icons.Outlined.VpnLockO, Icons.Sharp.VpnLockS),
        Icon("signal", "Signal", Icons.Rounded.SignalCellularAltR, Icons.Outlined.SignalCellularAltO, Icons.Sharp.SignalCellularAltS),
        Icon("bluetooth", "Bluetooth", Icons.Rounded.BluetoothR, Icons.Outlined.BluetoothO, Icons.Sharp.BluetoothS),
        Icon("bluetooth_off", "BT off", Icons.Rounded.BluetoothDisabledR, Icons.Outlined.BluetoothDisabledO, Icons.Sharp.BluetoothDisabledS),
        Icon("bluetooth_on", "BT linked", Icons.Rounded.BluetoothConnectedR, Icons.Outlined.BluetoothConnectedO, Icons.Sharp.BluetoothConnectedS),
        Icon("headphones", "Headphones", Icons.Rounded.HeadphonesR, Icons.Outlined.HeadphonesO, Icons.Sharp.HeadphonesS),
        Icon("headset", "Headset", Icons.Rounded.HeadsetR, Icons.Outlined.HeadsetO, Icons.Sharp.HeadsetS),
        Icon("headset_off", "No headset", Icons.Rounded.HeadsetOffR, Icons.Outlined.HeadsetOffO, Icons.Sharp.HeadsetOffS),
        Icon("plane", "Plane", Icons.Rounded.AirplanemodeActiveR, Icons.Outlined.AirplanemodeActiveO, Icons.Sharp.AirplanemodeActiveS),
        Icon("plane_off", "Plane off", Icons.Rounded.AirplanemodeInactiveR, Icons.Outlined.AirplanemodeInactiveO, Icons.Sharp.AirplanemodeInactiveS),
        Icon("location", "Pin", Icons.Rounded.LocationOnR, Icons.Outlined.LocationOnO, Icons.Sharp.LocationOnS),
        Icon("location_off", "Pin off", Icons.Rounded.LocationOffR, Icons.Outlined.LocationOffO, Icons.Sharp.LocationOffS),
        Icon("near_me", "Near me", Icons.Rounded.NearMeR, Icons.Outlined.NearMeO, Icons.Sharp.NearMeS),
        Icon("navigation", "Arrow", Icons.Rounded.NavigationR, Icons.Outlined.NavigationO, Icons.Sharp.NavigationS),
        Icon("directions", "Directions", Icons.Rounded.DirectionsR, Icons.Outlined.DirectionsO, Icons.Sharp.DirectionsS),
        Icon("map", "Map", Icons.Rounded.MapR, Icons.Outlined.MapO, Icons.Sharp.MapS),
        Icon("car", "Car", Icons.Rounded.DirectionsCarR, Icons.Outlined.DirectionsCarO, Icons.Sharp.DirectionsCarS),
        Icon("sun", "Sun", Icons.Rounded.WbSunnyR, Icons.Outlined.WbSunnyO, Icons.Sharp.WbSunnyS),
        Icon("moon", "Moon", Icons.Rounded.DarkModeR, Icons.Outlined.DarkModeO, Icons.Sharp.DarkModeS),
        Icon("light", "Light", Icons.Rounded.LightModeR, Icons.Outlined.LightModeO, Icons.Sharp.LightModeS),
        Icon("theme", "Contrast", Icons.Rounded.Brightness4R, Icons.Outlined.Brightness4O, Icons.Sharp.Brightness4S),
        Icon("brightness", "Auto bright", Icons.Rounded.BrightnessAutoR, Icons.Outlined.BrightnessAutoO, Icons.Sharp.BrightnessAutoS),
        Icon("bright", "Bright", Icons.Rounded.Brightness7R, Icons.Outlined.Brightness7O, Icons.Sharp.Brightness7S),
        Icon("rotate", "Rotate", Icons.Rounded.ScreenRotationR, Icons.Outlined.ScreenRotationO, Icons.Sharp.ScreenRotationS),
        Icon("rotate_lock", "Rotate lock", Icons.Rounded.ScreenLockRotationR, Icons.Outlined.ScreenLockRotationO, Icons.Sharp.ScreenLockRotationS),
        Icon("usb", "USB", Icons.Rounded.UsbR, Icons.Outlined.UsbO, Icons.Sharp.UsbS),
        Icon("eject", "Eject", Icons.Rounded.EjectR, Icons.Outlined.EjectO, Icons.Sharp.EjectS),
        Icon("sd", "SD card", Icons.Rounded.SdCardR, Icons.Outlined.SdCardO, Icons.Sharp.SdCardS),
        Icon("storage", "Storage", Icons.Rounded.StorageR, Icons.Outlined.StorageO, Icons.Sharp.StorageS),
        Icon("lock", "Lock", Icons.Rounded.LockR, Icons.Outlined.LockO, Icons.Sharp.LockS),
        Icon("unlock", "Unlock", Icons.Rounded.LockOpenR, Icons.Outlined.LockOpenO, Icons.Sharp.LockOpenS),
        Icon("fingerprint", "Fingerprint", Icons.Rounded.FingerprintR, Icons.Outlined.FingerprintO, Icons.Sharp.FingerprintS),
        Icon("face", "Face", Icons.Rounded.FaceR, Icons.Outlined.FaceO, Icons.Sharp.FaceS),
        Icon("security", "Shield", Icons.Rounded.SecurityR, Icons.Outlined.SecurityO, Icons.Sharp.SecurityS),
        Icon("bell", "Bell", Icons.Rounded.NotificationsR, Icons.Outlined.NotificationsO, Icons.Sharp.NotificationsS),
        Icon("bell_off", "Bell off", Icons.Rounded.NotificationsOffR, Icons.Outlined.NotificationsOffO, Icons.Sharp.NotificationsOffS),
        Icon("bell_ring", "Ringing", Icons.Rounded.NotificationsActiveR, Icons.Outlined.NotificationsActiveO, Icons.Sharp.NotificationsActiveS),
        Icon("vibrate", "Vibrate", Icons.Rounded.VibrationR, Icons.Outlined.VibrationO, Icons.Sharp.VibrationS),
        Icon("dnd", "DND", Icons.Rounded.DoNotDisturbOnR, Icons.Outlined.DoNotDisturbOnO, Icons.Sharp.DoNotDisturbOnS),
        Icon("dnd_off", "DND off", Icons.Rounded.DoNotDisturbOffR, Icons.Outlined.DoNotDisturbOffO, Icons.Sharp.DoNotDisturbOffS),
        Icon("speaker", "Speaker", Icons.Rounded.VolumeUpR, Icons.Outlined.VolumeUpO, Icons.Sharp.VolumeUpS),
        Icon("speaker_low", "Quiet", Icons.Rounded.VolumeDownR, Icons.Outlined.VolumeDownO, Icons.Sharp.VolumeDownS),
        Icon("mute", "Mute", Icons.Rounded.VolumeOffR, Icons.Outlined.VolumeOffO, Icons.Sharp.VolumeOffS),
        Icon("mic", "Mic", Icons.Rounded.MicR, Icons.Outlined.MicO, Icons.Sharp.MicS),
        Icon("mic_off", "Mic off", Icons.Rounded.MicOffR, Icons.Outlined.MicOffO, Icons.Sharp.MicOffS),
        Icon("music", "Music", Icons.Rounded.MusicNoteR, Icons.Outlined.MusicNoteO, Icons.Sharp.MusicNoteS),
        Icon("eq", "Sound", Icons.Rounded.GraphicEqR, Icons.Outlined.GraphicEqO, Icons.Sharp.GraphicEqS),
        Icon("equalizer", "Bars", Icons.Rounded.EqualizerR, Icons.Outlined.EqualizerO, Icons.Sharp.EqualizerS),
        Icon("album", "Album", Icons.Rounded.AlbumR, Icons.Outlined.AlbumO, Icons.Sharp.AlbumS),
        Icon("play", "Play", Icons.Rounded.PlayArrowR, Icons.Outlined.PlayArrowO, Icons.Sharp.PlayArrowS),
        Icon("play_circle", "Play circle", Icons.Rounded.PlayCircleFilledR, Icons.Outlined.PlayCircleFilledO, Icons.Sharp.PlayCircleFilledS),
        Icon("pause", "Pause", Icons.Rounded.PauseR, Icons.Outlined.PauseO, Icons.Sharp.PauseS),
        Icon("torch", "Torch", Icons.Rounded.HighlightR, Icons.Outlined.HighlightO, Icons.Sharp.HighlightS),
        Icon("flash_off", "Flash off", Icons.Rounded.FlashOffR, Icons.Outlined.FlashOffO, Icons.Sharp.FlashOffS),
        Icon("speed", "Speed", Icons.Rounded.SpeedR, Icons.Outlined.SpeedO, Icons.Sharp.SpeedS),
        Icon("data", "Data", Icons.Rounded.DataUsageR, Icons.Outlined.DataUsageO, Icons.Sharp.DataUsageS),
        Icon("download", "Download", Icons.Rounded.FileDownloadR, Icons.Outlined.FileDownloadO, Icons.Sharp.FileDownloadS),
        Icon("cloud_download", "Cloud down", Icons.Rounded.CloudDownloadR, Icons.Outlined.CloudDownloadO, Icons.Sharp.CloudDownloadS),
        Icon("upload", "Upload", Icons.Rounded.FileUploadR, Icons.Outlined.FileUploadO, Icons.Sharp.FileUploadS),
        Icon("sync", "Sync", Icons.Rounded.SyncR, Icons.Outlined.SyncO, Icons.Sharp.SyncS),
        Icon("timer", "Timer", Icons.Rounded.TimerR, Icons.Outlined.TimerO, Icons.Sharp.TimerS),
        Icon("alarm", "Alarm", Icons.Rounded.AlarmR, Icons.Outlined.AlarmO, Icons.Sharp.AlarmS),
        Icon("hourglass", "Hourglass", Icons.Rounded.HourglassEmptyR, Icons.Outlined.HourglassEmptyO, Icons.Sharp.HourglassEmptyS),
        Icon("event", "Calendar", Icons.Rounded.EventR, Icons.Outlined.EventO, Icons.Sharp.EventS),
        Icon("phone", "Phone", Icons.Rounded.CallR, Icons.Outlined.CallO, Icons.Sharp.CallS),
        Icon("call_end", "Hang up", Icons.Rounded.CallEndR, Icons.Outlined.CallEndO, Icons.Sharp.CallEndS),
        Icon("phone_talk", "Talking", Icons.Rounded.PhoneInTalkR, Icons.Outlined.PhoneInTalkO, Icons.Sharp.PhoneInTalkS),
        Icon("record", "Record", Icons.Rounded.FiberManualRecordR, Icons.Outlined.FiberManualRecordO, Icons.Sharp.FiberManualRecordS),
        Icon("rec", "Rec", Icons.Rounded.RadioButtonCheckedR, Icons.Outlined.RadioButtonCheckedO, Icons.Sharp.RadioButtonCheckedS),
        Icon("videocam", "Video", Icons.Rounded.VideocamR, Icons.Outlined.VideocamO, Icons.Sharp.VideocamS),
        Icon("camera", "Camera", Icons.Rounded.PhotoCameraR, Icons.Outlined.PhotoCameraO, Icons.Sharp.PhotoCameraS),
        Icon("cast", "Cast", Icons.Rounded.CastR, Icons.Outlined.CastO, Icons.Sharp.CastS),
        Icon("watch", "Watch", Icons.Rounded.WatchR, Icons.Outlined.WatchO, Icons.Sharp.WatchS),
        Icon("smartphone", "Phone", Icons.Rounded.SmartphoneR, Icons.Outlined.SmartphoneO, Icons.Sharp.SmartphoneS),
        Icon("laptop", "Laptop", Icons.Rounded.LaptopR, Icons.Outlined.LaptopO, Icons.Sharp.LaptopS),
        Icon("note", "Note", Icons.Rounded.DescriptionR, Icons.Outlined.DescriptionO, Icons.Sharp.DescriptionS),
        Icon("edit", "Pencil", Icons.Rounded.EditR, Icons.Outlined.EditO, Icons.Sharp.EditS),
        Icon("keyboard", "Keyboard", Icons.Rounded.KeyboardR, Icons.Outlined.KeyboardO, Icons.Sharp.KeyboardS),
        Icon("email", "Mail", Icons.Rounded.EmailR, Icons.Outlined.EmailO, Icons.Sharp.EmailS),
        Icon("home", "Home", Icons.Rounded.HomeR, Icons.Outlined.HomeO, Icons.Sharp.HomeS),
        Icon("work", "Work", Icons.Rounded.WorkR, Icons.Outlined.WorkO, Icons.Sharp.WorkS),
        Icon("settings", "Settings", Icons.Rounded.SettingsR, Icons.Outlined.SettingsO, Icons.Sharp.SettingsS),
        Icon("language", "Globe", Icons.Rounded.LanguageR, Icons.Outlined.LanguageO, Icons.Sharp.LanguageS),
        Icon("cloud", "Cloud", Icons.Rounded.CloudR, Icons.Outlined.CloudO, Icons.Sharp.CloudS),
        Icon("umbrella", "Umbrella", Icons.Rounded.BeachAccessR, Icons.Outlined.BeachAccessO, Icons.Sharp.BeachAccessS),
        Icon("snow", "Snow", Icons.Rounded.AcUnitR, Icons.Outlined.AcUnitO, Icons.Sharp.AcUnitS),
        Icon("fire", "Fire", Icons.Rounded.WhatshotR, Icons.Outlined.WhatshotO, Icons.Sharp.WhatshotS),
        Icon("heart", "Heart", Icons.Rounded.FavoriteR, Icons.Outlined.FavoriteO, Icons.Sharp.FavoriteS),
        Icon("star", "Star", Icons.Rounded.StarR, Icons.Outlined.StarO, Icons.Sharp.StarS),
        Icon("check", "Tick", Icons.Rounded.CheckCircleR, Icons.Outlined.CheckCircleO, Icons.Sharp.CheckCircleS),
        Icon("info", "Info", Icons.Rounded.InfoR, Icons.Outlined.InfoO, Icons.Sharp.InfoS),
        Icon("warning", "Warning", Icons.Rounded.WarningR, Icons.Outlined.WarningO, Icons.Sharp.WarningS),
        Icon("error", "Error", Icons.Rounded.ErrorR, Icons.Outlined.ErrorO, Icons.Sharp.ErrorS),
        Icon("trophy", "Trophy", Icons.Rounded.EmojiEventsR, Icons.Outlined.EmojiEventsO, Icons.Sharp.EmojiEventsS),
        Icon("gift", "Gift", Icons.Rounded.CardGiftcardR, Icons.Outlined.CardGiftcardO, Icons.Sharp.CardGiftcardS),
        Icon("pets", "Pets", Icons.Rounded.PetsR, Icons.Outlined.PetsO, Icons.Sharp.PetsS),
        Icon("coffee", "Coffee", Icons.Rounded.LocalCafeR, Icons.Outlined.LocalCafeO, Icons.Sharp.LocalCafeS),
        Icon("food", "Food", Icons.Rounded.RestaurantR, Icons.Outlined.RestaurantO, Icons.Sharp.RestaurantS),
        Icon("cart", "Cart", Icons.Rounded.ShoppingCartR, Icons.Outlined.ShoppingCartO, Icons.Sharp.ShoppingCartS),
        )
    }
    private val byKey: Map<String, Icon> by lazy { icons.associateBy { it.key } }

    /** Every icon a user can pick, with a friendly name (Rounded style). */
    val all: List<Pair<String, String>> by lazy { icons.map { it.key to it.label } }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val cache = HashMap<String, Path>()

    /** Splits "wifi@o" into the icon and its style. */
    private fun vectorFor(name: String): ImageVector? {
        val key = name.substringBefore('@')
        val icon = byKey[key] ?: return null
        return when (name.substringAfter('@', "")) {
            "o" -> icon.outlined
            "s" -> icon.sharp
            else -> icon.rounded
        }
    }

    /** The icon's outline as one path in its 24-unit box. */
    private fun pathFor(name: String): Path? {
        cache[name]?.let { return it }
        IconLibrary.get(name)?.let { e ->
            return PathParser().parsePathString(e.path).toPath().asAndroidPath().also { cache[name] = it }
        }
        val vec = vectorFor(name) ?: return null
        val out = Path()
        fun walk(g: VectorGroup) {
            for (node in g) {
                when (node) {
                    is VectorGroup -> walk(node)
                    is VectorPath -> {
                        val p = PathParser().addPathNodes(node.pathData).toPath().asAndroidPath()
                        p.fillType = if (node.pathFillType == PathFillType.EvenOdd) Path.FillType.EVEN_ODD else Path.FillType.WINDING
                        out.addPath(p)
                    }
                }
            }
        }
        walk(vec.root)
        val scale = 24f / vec.viewportWidth
        if (scale != 1f) out.transform(android.graphics.Matrix().apply { setScale(scale, scale) })
        cache[name] = out
        return out
    }

    fun has(name: String) = byKey.containsKey(name.substringBefore('@')) || IconLibrary.get(name) != null

    /** The name people see for an icon, or null if there is no such icon. */
    fun label(name: String): String? = byKey[name.substringBefore('@')]?.label ?: IconLibrary.get(name)?.label

    private const val SMALL = 32
    private val small = HashMap<String, IntArray>()

    /** A tiny picture of the icon, to compare it with others. */
    private fun smallOf(name: String) = small.getOrPut(name) {
        val b = android.graphics.Bitmap.createBitmap(SMALL, SMALL, android.graphics.Bitmap.Config.ARGB_8888)
        draw(Canvas(b), name, 0f, SMALL / 2f, SMALL.toFloat(), android.graphics.Color.WHITE)
        IntArray(SMALL * SMALL).also { px ->
            b.getPixels(px, 0, SMALL, 0, 0, SMALL, SMALL)
            for (i in px.indices) px[i] = px[i] ushr 24
        }
    }

    /** How different two icons look, from 0 (the same) to 1 (nothing in common). */
    fun difference(a: String, b: String): Float {
        val p = smallOf(a)
        val q = smallOf(b)
        var off = 0L
        var all = 0L
        for (i in p.indices) {
            off += kotlin.math.abs(p[i] - q[i])
            all += maxOf(p[i], q[i])
        }
        return if (all == 0L) 0f else off.toFloat() / all
    }

    /** [names] without the ones that look the same as one before them. */
    fun distinct(names: List<String>): List<String> {
        val out = ArrayList<String>()
        names.forEach { n -> if (out.none { it == n || difference(it, n) < 0.06f }) out.add(n) }
        return out
    }

    /** Draws icon [name] in a square of [s] whose left edge is [x] and middle is [cy]. */
    fun draw(c: Canvas, name: String, x: Float, cy: Float, s: Float, color: Int) {
        val p = pathFor(name)
        if (p == null) {
            fill.color = color
            c.drawCircle(x + s / 2, cy, s * 0.36f, fill)
            return
        }
        fill.color = color
        c.save()
        c.translate(x, cy - s / 2)
        c.scale(s / 24f, s / 24f)
        c.drawPath(p, fill)
        c.restore()
    }

    /** A slash through an icon, for things that turned off. */
    fun slash(c: Canvas, x: Float, cy: Float, s: Float, color: Int, gapColor: Int) {
        stroke.strokeWidth = s * 0.2f
        stroke.color = gapColor
        c.drawLine(x + s * 0.08f, cy - s * 0.48f, x + s * 0.92f, cy + s * 0.48f, stroke)
        stroke.strokeWidth = s * 0.1f
        stroke.color = color
        c.drawLine(x + s * 0.08f, cy - s * 0.48f, x + s * 0.92f, cy + s * 0.48f, stroke)
    }
}
