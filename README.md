# MarketIhale

Vault tabanlı **Market**, **İhale** (açık satış), **/sat** ve **Set Menüsü** eklentisi. Spigot / Paper / Purpur 1.16.5 – 1.21.x.

## Gereksinimler
- Vault + bir ekonomi eklentisi (EssentialsX vb.)

## Komutlar
| Komut | Açıklama | Yetki |
|---|---|---|
| `/market` | Market menüsü | `market.kullan` |
| `/market urunsatis <fiyat> <stok\|sinirsiz>` | Market oyunculara satar (Satın Al menüsü) | `market.admin` |
| `/market urunalis <fiyat> <stok\|sinirsiz>` | Sadece `gui.yml`'de `ana-menu.sat.eski-menu: true` ise: eski alış listesi | `market.admin` |
| `/market urunsil <satis\|alis> <slot>` | Ürün siler | `market.admin` |
| `/market reload` | Tüm yml'leri yeniden yükler | `market.admin` |
| `/ihale` | Tüm ihaleler (54 slot, sayfalı) | `ihale.kullan` |
| `/ihale <oyuncu>` | Oyuncunun ihaleleri | `ihale.kullan` |
| `/ihale ekle <fiyat> <adet\|hepsi>` | Eldeki eşyayı ihaleye koyar (fiyat adet başınadır) | `ihale.ekle` |
| `/ihalelerim` | Kendi ihalelerini düzenle | `ihale.kullan` |
| `/ihale reload` | Yml'leri yeniden yükler | `ihale.admin` |
| `/sat`, `/sell` | 54 slotluk satış menüsü; menü kapanınca içindekiler satılır | `sat.kullan` |
| `/fiyat ekle <fiyat>` | Eldeki eşyanın adet başı `/sat` fiyatını ayarlar | `fiyat.admin` |
| `/fiyat sil`, `/fiyat bak` | Eldeki eşyanın fiyatını siler / gösterir | `fiyat.admin` |
| `/setmenu` (`/setler`) | Set Menüsü (`/market` içinden de açılır) | `set.kullan` |
| `/setmenu olustur <set> <isim>` | Eldeki kafayla set açar | `set.admin` |
| `/setmenu malzeme <ad>` | Eldeki özel eşyayı ödeme malzemesi yapar | `set.admin` |
| `/setmenu parca <set> <ödeme>` | Eldeki eşyayı sete parça ekler | `set.admin` |
| `/setmenu odeme <set> <no> <ödeme>` | Parçanın ödemesini değiştirir | `set.admin` |
| `/setmenu sil <set> [no]` | Seti veya parçayı siler | `set.admin` |

Ödeme, boşlukla ayrılmış istediğin kadar `ad:adet` satırıdır: `eco:90000 altin2:24 pixelcoin:8 DIAMOND:5`.
`eco` para, `altin2` / `pixelcoin` kaydettiğin malzemeler, `DIAMOND` düz eşyadır.

`ihale.limit.<sayı>` yetkisi oyuncunun ihale limitini artırır (en fazla 18).

## Dosyalar
- `config.yml`: mesajlar, title'lar, bekleme süreleri, limitler, vergi, yasaklı eşyalar
- `gui.yml`: market menüleri ve ürünleri (fiyat, stok, lore, parlama, komut, title)
- `setler.yml`: setler, parçalar, ödemeler ve ödeme malzemeleri
- `fiyatlar.yml`: `/sat` fiyatları (düz eşyalar elle de yazılabilir: `DIAMOND: 10.5`)
- `ihaleler.yml`: aktif ihaleler (anlık yazılır, elle düzenleme birkaç saniyede oyuna yansır)

Yml'ler `dosya-izleme-saniye` aralığıyla otomatik izlenir. Bozuk bir yml kaydedilirse bellekteki veri korunur, konsola uyarı düşer.

## Test
Her commit'te eklenti gerçek sunucularda (1.16.5, 1.18.2 Purpur, 1.20.4, 1.21.1, 1.21.8, 1.21.11) botlarla denenir: `test/e2e.js`.

## Build
```
mvn clean package
```
Çıktı: `target/MarketIhale-<sürüm>.jar`. GitHub'a `v1.4.1` gibi bir tag atılırsa Actions jar'ı derler, testler geçerse Release'e ekler.
