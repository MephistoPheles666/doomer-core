# Verifying Doomer-core 1.0.19

The reports in this folder are about this one file:

- `DoomerCore_26.3_1.0.19.jar`, 322,132,034 bytes
- SHA-256 `a28d61c4452d2c2e9a3e9b26eaf985c6dc57db4f019b2fecc48f6685ea8bb9ae`

## Scan results, 28 November 2026

| Scanner | Result |
|---|---|
| VirusTotal | 0 malicious, 0 suspicious. 63 engines detected nothing; 7 do not support the file type, 1 timed out and 1 failed. |
| Microsoft Defender, run locally | The report states no threats in the jar or in its 650 extracted files. |

Full reports: [VirusTotal, text](DoomerCore_26.3_1.0.19_VirusTotal_Report.txt), [VirusTotal, JSON](DoomerCore_26.3_1.0.19_VirusTotal_Report.json), [Microsoft Defender](DoomerCore_26.3_1.0.19_Defender_Report_20261128_235342.txt).

You do not have to trust the copies here: [VirusTotal shows its own result for this file](https://www.virustotal.com/gui/file/a28d61c4452d2c2e9a3e9b26eaf985c6dc57db4f019b2fecc48f6685ea8bb9ae). The Defender report was generated on the publisher's computer and is not signed.

## Check your download

```
Get-FileHash .\DoomerCore_26.3_1.0.19.jar -Algorithm SHA256
```

On Linux or macOS use `sha256sum` or `shasum -a 256`.

## Rebuild the same file from this source

With JDK 25:

```
./gradlew build
```

`build/libs/DoomerCore_26.3-1.0.19.jar` (the name differs by one character) has the SHA-256 above, byte for byte, so the scanned jar is what this source builds. This was checked on Windows with Oracle JDK 25.0.5 from a fresh Git clone; other systems and JDKs have not been tried. It holds for the 1.0.19 sources: changing anything that goes into the jar changes the hash. `.gitattributes` turns line ending conversion off for this reason.

## What this does and does not show

A clean scan means the scanners recognised no known threat. It does not prove that any program is harmless. The source is here to read, and the rebuild above ties it to the scanned file.
