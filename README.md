# raect-native-esp-ble-ota-archived
使用 `craete-react-native-libary`创建  
[ESP BLE OTA Android 此为该库在react native 上的封装](https://github.com/EspressifApps/esp-ble-ota-android)

## *只支持Android*
## *For Android only*
![img](1.jpeg)

## Example
```ts
export default function App() {
  const [allDevices, setAllDevices] = useState<any[]>([]);
  const [selectedDevice, setSelectedDevice] = useState<any>(null);
  const [otaStatus, setOtaStatus] = useState({
    progress: 0,
    isUpdating: false,
  });
  const [logs, setLogs] = useState<string[]>([]);

  const parseEspExtraInfo = (device: any) => {
    const base64Data = device.manufacturerData?.[ESP_COMPANY_ID_STR];

    if (!base64Data)
      return { productId: "Unknown", version: "N/A", isEsp: false };

    try {
      const data = Buffer.from(base64Data, "base64");

      // 乐鑫协议逻辑: data[2..3] 为 ProductID (小端), data[4..5] 为 Version (小端)
      if (data.length >= 6) {
        const productId =
          `0x${data[3].toString(16).padStart(2, "0")}${data[2].toString(16).padStart(2, "0")}`.toUpperCase();
        const version = (data[4] & 0xff) | ((data[5] << 8) & 0xff00);
        return { productId, version: version.toString(), isEsp: true };
      }
    } catch (e) {
      return { productId: "Error", version: "N/A", isEsp: true };
    }
    return { productId: "Legacy", version: "N/A", isEsp: true };
  };

  const processedDevices = useMemo(() => {
    // 将乐鑫设备排在前面
    return allDevices.map((d) => {
      const extra = parseEspExtraInfo(d);
      const isOtaSupported = d.uuids?.some((u: string) =>
        u.toLowerCase().includes("8018"),
      );
      return { ...d, ...extra, isOtaSupported };
    });
  }, [allDevices]);

  useEffect(() => {
    const subscription = EspBleOta.onProgress((data) => {
      setOtaStatus((prev) => ({ ...prev, progress: data.progress }));
    });
    return () => subscription.remove();
  }, []);

  const addLog = (msg: string) => {
    setLogs((prev) =>
      [`[${new Date().toLocaleTimeString()}] ${msg}`, ...prev].slice(0, 30),
    );
  };

  const handleScan = async () => {
    addLog("正在进行全量扫描...");
    try {
      const results = await EspBleOta.scanDevices();
      setAllDevices(results);
      addLog(`找到 ${results.length} 个设备`);
    } catch (e: any) {
      addLog(`扫描失败: ${e.message}`);
    }
  };

  const runOtaUpdate = async () => {
    if (!selectedDevice) return;

    try {
      const result = await DocumentPicker.getDocumentAsync({
        type: "application/octet-stream",
      });

      if (result.canceled) return;

      setOtaStatus({ progress: 0, isUpdating: true });
      addLog(`开始推送固件至: ${selectedDevice.address}`);

      const firmwareUri = result.assets[0].uri;
      const success = await EspBleOta.startOta(
        selectedDevice.address,
        firmwareUri,
        true,
        true,
      );

      if (success) {
        addLog("OTA 发送完成！");
      }
    } catch (e: any) {
      addLog(`OTA 异常: ${e.message}`);
    } finally {
      setOtaStatus((prev) => ({ ...prev, isUpdating: false }));
    }
  };

  const renderDeviceItem = ({ item }: { item: any }) => {
    return (
      <TouchableOpacity
        style={[
          styles.deviceItem,
          selectedDevice?.address === item.address && styles.selectedItem,
        ]}
        onPress={() => setSelectedDevice(item)}
      >
        <View style={styles.deviceHeader}>
          <Text style={[styles.deviceName]}>{item.name || "Unnamed"}</Text>
          <Text style={styles.rssi}>{item.rssi} dBm</Text>
        </View>
        <Text style={styles.address}>{item.address}</Text>

        <View style={styles.espInfoRow}>
          <Text style={styles.debugBadge}>PID: {item.productId}</Text>
          <Text style={styles.debugBadge}>Ver: {item.version}</Text>
          {item.isOtaSupported && (
            <Text style={styles.otaBadge}>OTA READY</Text>
          )}
          {!item.isEsp && <Text style={styles.unknownBadge}>非乐鑫数据包</Text>}
        </View>
      </TouchableOpacity>
    );
  };

  return (
    <SafeAreaView style={styles.container}>
      <View style={styles.actionBox}>
        <Button
          title="SCAN AGAIN"
          onPress={handleScan}
          disabled={otaStatus.isUpdating}
        />
      </View>

      <FlatList
        data={processedDevices}
        keyExtractor={(item) => item.address}
        renderItem={renderDeviceItem}
        contentContainerStyle={styles.list}
      />

      {selectedDevice && (
        <View style={styles.footer}>
          <Text style={styles.footerTitle}>已选: {selectedDevice.address}</Text>
          {otaStatus.isUpdating && (
            <View style={styles.progressTrack}>
              <View
                style={[
                  styles.progressBar,
                  { width: `${otaStatus.progress}%` },
                ]}
              />
              <Text style={styles.progressLabel}>{otaStatus.progress}%</Text>
            </View>
          )}
          <Button
            title={otaStatus.isUpdating ? "升级中..." : "选择固件并开始 OTA"}
            onPress={runOtaUpdate}
            disabled={otaStatus.isUpdating}
          />
        </View>
      )}
    </SafeAreaView>
  );
}
```
