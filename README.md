# MarketIhale

Vault tabanlı **Market** ve **İhale** (açık satış) eklentisi. Spigot / Paper 1.16 – 1.21.x.

## Gereksinimler
- Vault + bir ekonomi eklentisi (EssentialsX vb.)

## Komutlar
| Komut | Açıklama | Yetki |
|---|---|---|
| `/market` | Market menüsü | `market.kullan` |
| `/market urunsatis <fiyat> <stok\|sinirsiz>` | Market oyunculara satar (Satın Al menüsü) | `market.admin` |
| `/market urunalis <fiyat> <stok\|sinirsiz>` | Market oyunculardan satın alır (Sat menüsü) | `market.admin` |
| `/market urunsil <satis\|alis> <slot>` | Ürün siler | `market.admin` |
| `/market reload` | Tüm yml'leri yeniden yükler | `market.admin` |
| `/ihale` | Tüm ihaleler (54 slot, sayfalı) | `ihale.kullan` |
| `/ihale <oyuncu>` | Oyuncunun ihaleleri | `ihale.kullan` |
| `/ihale ekle <fiyat> <adet\|hepsi>` | Eldeki eşyayı ihaleye koyar (fiyat adet başınadır) | `ihale.ekle` |
| `/ihalelerim` | Kendi ihalelerini düzenle | `ihale.kullan` |
| `/ihale reload` | Yml'leri yeniden yükler | `ihale.admin` |

`ihale.limit.<sayı>` yetkisi oyuncunun ihale limitini artırır (en fazla 18).

## Dosyalar
- `config.yml`: mesajlar, title'lar, bekleme süreleri, limitler, vergi, yasaklı eşyalar
- `gui.yml`: market menüleri ve ürünleri (fiyat, stok, lore, parlama, komut, title)
- `ihaleler.yml`: aktif ihaleler (anlık yazılır, elle düzenleme birkaç saniyede oyuna yansır)

Yml'ler `dosya-izleme-saniye` aralığıyla otomatik izlenir. Bozuk bir yml kaydedilirse bellekteki veri korunur, konsola uyarı düşer.

## Build
```
mvn clean package
```
Çıktı: `target/MarketIhale-<sürüm>.jar`. GitHub'a `v1.2.0` gibi bir tag atılırsa Actions jar'ı otomatik derleyip Release'e ekler.
