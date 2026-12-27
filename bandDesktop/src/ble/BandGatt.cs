using System;
using System.Linq;
using System.Threading.Tasks;
using System.Runtime.InteropServices.WindowsRuntime;
using Windows.Devices.Bluetooth;
using Windows.Devices.Bluetooth.GenericAttributeProfile;
using Windows.Storage.Streams;

// Die Standard-Ein- und -Ausgabe verbinden ausschließlich die beiden lokalen Prozesse.
class BandGatt {
    static Guid Id(string id) { return new Guid("0000" + id + "-0000-1000-8000-00805f9b34fb"); }

    static async Task<GattCharacteristic> Find(GattDeviceService service, string id) {
        var result = await service.GetCharacteristicsForUuidAsync(Id(id), BluetoothCacheMode.Uncached);
        return result.Characteristics.FirstOrDefault();
    }

    static async Task Subscribe(GattCharacteristic ch, bool pulse) {
        ch.ValueChanged += (sender, args) => {
            var bytes = args.CharacteristicValue.ToArray();
            if (!pulse) Console.WriteLine("RX " + Convert.ToBase64String(bytes));
            else if (bytes.Length >= 2 && ((bytes[0] & 1) == 0 || bytes.Length >= 3))
                Console.WriteLine("HR " + ((bytes[0] & 1) == 0 ? bytes[1] : BitConverter.ToUInt16(bytes, 1)));
        };
        var flag = ch.CharacteristicProperties.HasFlag(GattCharacteristicProperties.Notify)
            ? GattClientCharacteristicConfigurationDescriptorValue.Notify
            : GattClientCharacteristicConfigurationDescriptorValue.Indicate;
        if (await ch.WriteClientCharacteristicConfigurationDescriptorAsync(flag) != GattCommunicationStatus.Success)
            throw new InvalidOperationException();
    }

    static async Task<int> Run(string[] args) {
        var adapter = await BluetoothAdapter.GetDefaultAsync();
        if (adapter == null || !adapter.IsLowEnergySupported) return 2;
        if (args.Length == 0) { Console.WriteLine("BLE OK"); return 0; }
        using (var device = await BluetoothLEDevice.FromBluetoothAddressAsync(Convert.ToUInt64(args[0], 16))) {
            if (device == null) return 3;
            var services = await device.GetGattServicesForUuidAsync(Id("fe86"), BluetoothCacheMode.Uncached);
            using (var service = services.Services.FirstOrDefault()) {
                if (service == null || !device.Name.StartsWith("HUAWEI Band 8", StringComparison.OrdinalIgnoreCase)) return 4;
                var write = await Find(service, "fe01");
                var read = await Find(service, "fe02");
                if (write == null || read == null) return 5;
                await Subscribe(read, false);
                device.ConnectionStatusChanged += (sender, a) => {
                    if (sender.ConnectionStatus == BluetoothConnectionStatus.Disconnected) Environment.Exit(7);
                };
                try {
                    var hr = (await device.GetGattServicesForUuidAsync(Id("180d"))).Services.FirstOrDefault();
                    if (hr != null) {
                        var pulse = await Find(hr, "2a37");
                        if (pulse != null) await Subscribe(pulse, true);
                    }
                } catch (Exception) { /* Der Standard-Pulsdienst ist optional. */ }
                Console.WriteLine("READY " + service.Session.MaxPduSize);
                string line;
                while ((line = Console.ReadLine()) != null) {
                    var bytes = Convert.FromBase64String(line);
                    var status = await write.WriteValueAsync(bytes.AsBuffer(), GattWriteOption.WriteWithResponse);
                    if (status != GattCommunicationStatus.Success) return 6;
                    Console.WriteLine("OK");
                }
            }
        }
        return 0;
    }

    static int Main(string[] args) {
        try { return Run(args).GetAwaiter().GetResult(); }
        catch (Exception e) { Console.Error.WriteLine(e.GetType().Name); return 1; }
    }
}
