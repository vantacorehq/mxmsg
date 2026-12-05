package mxmsg;

import java.util.List;

public final class AllTests {
    static int checks;

    public static void main(String[] args) {
        iban();
        money();
        rules();
        pacs();
        pain();
        System.out.println("mxmsg: " + checks + " checks passed");
    }

    static void iban() {
        String[] known = {
            "DE89370400440532013000",
            "GB82WEST12345698765432",
            "FR1420041010050500013M02606",
            "NL91ABNA0417164300",
            "BE68539007547034",
            "CH9300762011623852957",
            "IT60X0542811101000000123456",
            "ES9121000418450200051332",
            "GR1601101250000000012300695",
            "SA0380000000608010167519"
        };
        for (String iban : known) {
            check(Iban.validate(iban).equals(iban), iban);
            check(Iban.validate(iban.toLowerCase()).equals(iban), "lower " + iban.substring(0, 2));
        }
        check(Iban.validate("DE89 3704 0044 0532 0130 00").equals("DE89370400440532013000"), "spaces");
        fails("BAD_IBAN", () -> Iban.validate("DE89370400440532013001"));
        fails("BAD_IBAN", () -> Iban.validate("DE8937040044053201300"));
        fails("BAD_IBAN", () -> Iban.validate("XX89370400440532013000"));
        String ua = Iban.withCheck("UA", "3223130000026007233566001");
        check(ua.startsWith("UA") && ua.length() == 29, "ua length");
        check(Iban.validate(ua).equals(ua), "ua check");
        fails("BAD_IBAN", () -> Iban.validate(ua.substring(0, 2) + "00" + ua.substring(4)));
    }

    static void money() {
        check(Money.of("EUR", 1000).format().equals("10.00"), "eur");
        check(Money.of("EUR", 5).format().equals("0.05"), "cents");
        check(Money.of("JPY", 150).format().equals("150"), "jpy");
        check(Money.of("UAH", 0).format().equals("0.00"), "zero");
        check(Money.parse("EUR", "10.00").minor() == 1000, "parse");
        check(Money.parse("EUR", "0.05").minor() == 5, "parse cents");
        check(Money.of("EUR", 1000).plus(Money.of("EUR", 250)).minor() == 1250, "plus");
        fails("BAD_MONEY", () -> Money.parse("EUR", "10"));
        fails("BAD_MONEY", () -> Money.parse("EUR", "10.0"));
        fails("BAD_MONEY", () -> Money.parse("EUR", "01.00"));
        fails("BAD_MONEY", () -> Money.of("EUR", -1));
        fails("BAD_MONEY", () -> Money.of("XXX", 1));
        fails("BAD_MONEY", () -> Money.of(null, 1));
        fails("BAD_MONEY", () -> new Money(null, 2, 1));
        fails("BAD_MONEY", () -> Money.parse(null, "1.00"));
        fails("BAD_MONEY", () -> Money.of("EUR", 1).plus(null));
        check(Money.parse("EUR", "92233720368547758.07").minor() == Long.MAX_VALUE, "long max");
        fails("BAD_MONEY", () -> Money.parse("EUR", "92233720368547758.08"));
        fails("BAD_MONEY", () -> Money.of("EUR", 1).plus(Money.of("UAH", 1)));
    }

    static void rules() {
        check(Rules.bic("DEUTDEFF").equals("DEUTDEFF"), "bic8");
        check(Rules.bic("DEUTDEFFXXX").equals("DEUTDEFFXXX"), "bic11");
        fails("BAD_BIC", () -> Rules.bic("deutdeff"));
        fails("BAD_BIC", () -> Rules.bic("DEUTDEF"));
        check(Rules.date("2024-02-29").equals("2024-02-29"), "leap");
        fails("BAD_DATE", () -> Rules.date("2023-02-29"));
        fails("BAD_DATE", () -> Rules.date("2024-02-30"));
        fails("BAD_DATE", () -> Rules.dateTime("2026-11-19T25:00:00Z"));
        check(Rules.dateTime("2026-11-19T12:00:00Z").endsWith("Z"), "utc");
        fails("BAD_UETR", () -> Rules.uetr("a1b2c3d4-e5f6-3789-a012-3456789abcde"));
        check(Rules.uetr("A1B2C3D4-E5F6-4789-A012-3456789ABCDE").charAt(0) == 'a', "uetr lower");
        fails("BAD_TOKEN", () -> Rules.token("ref\u0085value", 64, "BAD_TOKEN"));
        fails("BAD_ADDRESS", () -> new Pacs008.Address(null, null, null, "Berlin", "DEU"));
        fails("BAD_ADDRESS", () -> new Pacs008.Address("  x", null, null, "Berlin", "DE"));
        fails("BAD_ADDRESS", () -> new Pacs008.Address(null, null, null, "Berlin", "DE",
                java.util.Arrays.asList("Unit 5", null)));
        fails("BAD_COUNT", () -> new Pacs008.Message("M", "2026-11-19T12:00:00Z", "INDA",
                "DEUTDEFF", "ABNANL2A", java.util.Arrays.asList((Pacs008.Tx) null)));
        fails("BAD_COUNT", () -> new Pain001.Payment("P", "2026-11-20", "Alice", addr(),
                "DE89370400440532013000", "DEUTDEFF", java.util.Arrays.asList((Pain001.Credit) null)));
        fails("BAD_COUNT", () -> new Pain001.Message("M", "2026-11-19T12:00:00Z", "Alice",
                java.util.Arrays.asList((Pain001.Payment) null)));
    }

    static void pacs() {
        Pacs008.Message m = samplePacs();
        String xml = Pacs008.write(m);
        check(xml.contains("urn:iso:std:iso:20022:tech:xsd:pacs.008.001.08"), "ns");
        check(xml.contains("<NbOfTxs>1</NbOfTxs>"), "count written");
        check(!xml.contains("AdrLine"), "no unstructured");
        Pacs008.Message back = Pacs008.read(xml);
        check(back.equals(m), "roundtrip");
        check(xml.contains("&"), "escaped");
        fails("BAD_IBAN", () -> Pacs008.read(xml.replace("DE89370400440532013000", "DE89370400440532013001")));
        fails("BAD_COUNT", () -> Pacs008.read(xml.replace("<NbOfTxs>1</NbOfTxs>", "<NbOfTxs>2</NbOfTxs>")));
        String hybridXml = xml.replace("</Ctry>", "</Ctry><AdrLine>Unit 5</AdrLine><AdrLine>Floor 2</AdrLine>");
        Pacs008.Message hybrid = Pacs008.read(hybridXml);
        check(hybrid.transactions().get(0).debtorAddress().addressLines().equals(List.of("Unit 5", "Floor 2")),
                "pacs hybrid address parsed");
        check(Pacs008.read(Pacs008.write(hybrid)).equals(hybrid), "pacs hybrid roundtrip");
        String excessiveLines = xml.replace("</Ctry>",
                "</Ctry><AdrLine>One</AdrLine><AdrLine>Two</AdrLine><AdrLine>Three</AdrLine>");
        fails("BAD_ADDRESS", () -> Pacs008.read(excessiveLines));
        fails("BAD_ADDRESS", () -> new Pacs008.Address(null, null, null, "Berlin", "DE",
                List.of("One", "Two", "Three")));
        fails("BAD_XML", () -> Pacs008.read("<!DOCTYPE x [<!ENTITY e SYSTEM \"file:///etc/passwd\">]><x>&e;</x>"));
        fails("BAD_DATE", () -> new Pacs008.Tx(null, "E1", uetr(), Money.of("EUR", 1), "2023-02-29", "SHAR",
                "A", addr(), Iban.validate("DE89370400440532013000"), "DEUTDEFF",
                "B", addr(), "NL91ABNA0417164300", "ABNANL2A", null));
        Pacs008.Message two = new Pacs008.Message("M2", "2026-11-19T12:00:00Z", "INDA", "DEUTDEFF", "ABNANL2A",
                List.of(m.transactions().get(0), m.transactions().get(0)));
        Pacs008.Message twoBack = Pacs008.read(Pacs008.write(two));
        check(twoBack.transactions().size() == 2, "two tx");
        check(twoBack.transactions().get(1).amount().minor() == 1000, "second amount");
    }

    static void pain() {
        Pain001.Credit credit = new Pain001.Credit("E2E-1", Money.of("EUR", 2500), "Bob & Co",
                addr(), "NL91ABNA0417164300", "ABNANL2A", "invoice 19");
        Pain001.Credit credit2 = new Pain001.Credit("E2E-2", Money.of("EUR", 750), "Cara",
                addr(), "BE68539007547034", null, null);
        Pain001.Payment payment = new Pain001.Payment("P1", "2026-11-20", "Alice", addr(),
                "DE89370400440532013000", "DEUTDEFF", List.of(credit, credit2));
        Pain001.Message m = new Pain001.Message("MSG1", "2026-11-19T08:30:00Z", "Alice GmbH", List.of(payment));
        check(m.controlSum().minor() == 3250, "ctrl");
        String xml = Pain001.write(m);
        check(xml.contains("pain.001.001.09"), "pain ns");
        check(xml.contains("<CtrlSum>32.50</CtrlSum>"), "group sum");
        Pain001.Message back = Pain001.read(xml);
        check(back.equals(m), "pain roundtrip");
        fails("BAD_SUM", () -> Pain001.read(xml.replace("<CtrlSum>32.50</CtrlSum>", "<CtrlSum>32.51</CtrlSum>")));
        fails("BAD_COUNT", () -> Pain001.read(xml.replace("<NbOfTxs>2</NbOfTxs>", "<NbOfTxs>1</NbOfTxs>")));
        fails("BAD_MONEY", () -> new Pain001.Credit("E", Money.of("JPY", 1), "Cara", addr(),
                "BE68539007547034", null, null).amount().plus(Money.of("EUR", 1)));
        fails("BAD_XML", () -> Pain001.read(xml.replace("<PmtMtd>TRF</PmtMtd>", "<PmtMtd>CHK</PmtMtd>")));
        String unknownCreditChild = xml.replace("</CdtTrfTxInf>", "<Unexpected/><\\/CdtTrfTxInf>");
        fails("BAD_XML", () -> Pain001.read(unknownCreditChild));
        String unknownRemittanceChild = xml.replace("</Ustrd>", "</Ustrd><Unexpected/>");
        fails("BAD_XML", () -> Pain001.read(unknownRemittanceChild));
        String hybridXml = xml.replace("</Ctry>", "</Ctry><AdrLine>Unit 5</AdrLine>");
        Pain001.Message hybrid = Pain001.read(hybridXml);
        check(hybrid.payments().get(0).debtorAddress().addressLines().equals(List.of("Unit 5")),
                "pain debtor hybrid address parsed");
        check(Pain001.read(Pain001.write(hybrid)).equals(hybrid), "pain hybrid roundtrip");
        String excessiveLines = xml.replace("</Ctry>",
                "</Ctry><AdrLine>One</AdrLine><AdrLine>Two</AdrLine><AdrLine>Three</AdrLine>");
        fails("BAD_ADDRESS", () -> Pain001.read(excessiveLines));
    }

    static Pacs008.Message samplePacs() {
        Pacs008.Tx tx = new Pacs008.Tx("INS-1", "E2E-1", uetr(), Money.of("EUR", 1000), "2026-11-20", "SHAR",
                "Alice & Co", addr(), "DE89370400440532013000", "DEUTDEFF",
                "Bob", new Pacs008.Address("Dam", "1", "1012JS", "Amsterdam", "NL"),
                "NL91ABNA0417164300", "ABNANL2A", "salary");
        return new Pacs008.Message("MSG-1", "2026-11-19T12:00:00Z", "INDA", "DEUTDEFF", "ABNANL2A", List.of(tx));
    }

    static Pacs008.Address addr() {
        return new Pacs008.Address("Unter den Linden", "1", "10117", "Berlin", "DE");
    }

    static String uetr() {
        return "a1b2c3d4-e5f6-4789-a012-3456789abcde";
    }

    static void check(boolean ok, String message) {
        if (!ok) {
            throw new AssertionError(message);
        }
        checks++;
    }

    static void fails(String code, Runnable r) {
        try {
            r.run();
        } catch (MxException e) {
            check(code.equals(e.code), e.getMessage());
            return;
        }
        throw new AssertionError("expected " + code);
    }
}
