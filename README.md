![mxmsg](banner.svg)

# mxmsg

`pacs.008.001.08` and `pain.001.001.09` in Java. Amounts are minor units. An IBAN with a bad check digit is rejected. A control sum that does not match the payments is rejected.

JDK 17. No dependencies and no network.

Cross-border payment instructions on Swift have been ISO 20022 since 22 November 2025. Translation of the old MT messages is a paid contingency since 1 January 2026. On 27 August 2026, Swift announced a controlled extension of the Standards Release 2026 payments changes, including the structured-address timeline, with an updated schedule to be defined by December 2026. The September 2026 CBPR+ roadmap warns that its dates may no longer be accurate. This codec requires structured town and country fields and now supports hybrid addresses with up to two `AdrLine` elements. See [Swift's extension announcement](https://www.swift.com/insights/news/swift-accepts-community-request-extend-structured-address-migration-iso-20022-payment-messages) and [the CBPR+ roadmap](https://www.swift.com/sites/default/files/files/cbpr-phase2_roadmap_detailed.pdf). Status checked 2 December 2026.

## What it does not do

It does not open a Swift session, hold a key, or validate a message against the full CBPR+ schema. It supports structured and hybrid postal addresses (up to two `AdrLine` elements, with structured town and country still required). One currency per message. Supported currency codes are EUR, USD, GBP, CHF, UAH, PLN, SEK, NOK, DKK, CZK, RON, BGN and JPY. In `pacs.008`, every transaction in the message has the same instructing agent and the same instructed agent. `pain.001` is version `.001.09`: the requested execution date is `ReqdExctnDt/Dt`.

## IBAN

ISO 13616, mod 97 remainder 1. Spaces are ignored and letters are folded to upper case. Supported lengths: AT BE BG CH CZ DE DK EE ES FI FR GB GR HR HU IE IS IT LI LT LU LV NL NO PL PT RO SA SE SI SK UA.

## Run

```bash
make test
```

`make test` prints the total number of checks completed; the count changes as regression coverage grows.

## License

MIT.
