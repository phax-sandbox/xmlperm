# Examples for the wiki: name -> (xml, xsd or None, render mode, extra CLI args)
# Render modes: "table" (changed lines per variant), "doc" (whole document per variant), "head" (document start)

XS = "xmlns:xs='http://www.w3.org/2001/XMLSchema'"

def schema (body):
  return "<xs:schema " + XS + ">" + body + "</xs:schema>"

def root (name, content, attrs = ""):
  return "<xs:element name='" + name + "'><xs:complexType" + attrs + "><xs:sequence>" + content + "</xs:sequence></xs:complexType></xs:element>"

EX = {}

EX["identity"] = ('''<Order>
  <?xmlperm mutator="identity" description="The unchanged document"?>
  <ID>A1</ID>
</Order>''', None, "table", [])

EX["remove"] = ('''<Order>
  <?xmlperm mutator="remove"?>
  <ID>A1</ID>
  <?xmlperm mutator="remove"?>
  <Note>Urgent</Note>
  <?xmlperm mutator="remove" attribute="unit"?>
  <Quantity unit="EA">5</Quantity>
</Order>''', schema (root ("Order", "<xs:element name='ID' type='xs:string'/><xs:element name='Note' type='xs:string' minOccurs='0'/>"
  "<xs:element name='Quantity'><xs:complexType><xs:simpleContent><xs:extension base='xs:integer'>"
  "<xs:attribute name='unit' type='xs:string' use='required'/></xs:extension></xs:simpleContent></xs:complexType></xs:element>")), "table", [])

EX["empty"] = ('''<Order>
  <?xmlperm mutator="empty"?>
  <Name>ACME</Name>
  <?xmlperm mutator="empty" remove-attributes="true"?>
  <Address country="DE"><City>Vienna</City></Address>
</Order>''', schema (root ("Order", "<xs:element name='Name'><xs:simpleType><xs:restriction base='xs:string'><xs:minLength value='1'/></xs:restriction></xs:simpleType></xs:element>"
  "<xs:element name='Address'><xs:complexType><xs:sequence><xs:element name='City' type='xs:string' minOccurs='0'/></xs:sequence>"
  "<xs:attribute name='country' type='xs:string'/></xs:complexType></xs:element>")), "table", [])

EX["values"] = ('''<Order>
  <?xmlperm mutator="values" attribute="currencyID" values="EUR, USD, XXX"?>
  <Amount currencyID="EUR">100.00</Amount>
  <?xmlperm mutator="values" values="1,5|2,5" separator="|"?>
  <Note>-</Note>
</Order>''', schema (root ("Order", "<xs:element name='Amount'><xs:complexType><xs:simpleContent><xs:extension base='xs:decimal'>"
  "<xs:attribute name='currencyID' use='required'><xs:simpleType><xs:restriction base='xs:token'><xs:enumeration value='EUR'/><xs:enumeration value='USD'/></xs:restriction></xs:simpleType></xs:attribute>"
  "</xs:extension></xs:simpleContent></xs:complexType></xs:element><xs:element name='Note' type='xs:string'/>")), "table", [])

EX["whitespace"] = ('''<Order>
  <?xmlperm mutator="whitespace" list="space" length="2"?>
  <Code>ABC</Code>
</Order>''', schema (root ("Order", "<xs:element name='Code' type='xs:NCName'/>")), "table", [])

EX["length"] = ('''<Order>
  <?xmlperm mutator="length"?>
  <Name>ACME</Name>
  <?xmlperm mutator="length" lengths="3, 8" charset="numeric"?>
  <Ref>X</Ref>
</Order>''', schema (root ("Order", "<xs:element name='Name'><xs:simpleType><xs:restriction base='xs:string'><xs:minLength value='2'/><xs:maxLength value='5'/></xs:restriction></xs:simpleType></xs:element>"
  "<xs:element name='Ref' type='xs:string'/>")), "table", [])

EX["number"] = ('''<Order>
  <?xmlperm mutator="number"?>
  <Amount>10.50</Amount>
</Order>''', schema (root ("Order", "<xs:element name='Amount'><xs:simpleType><xs:restriction base='xs:decimal'>"
  "<xs:minInclusive value='0'/><xs:maxInclusive value='1000'/><xs:fractionDigits value='2'/></xs:restriction></xs:simpleType></xs:element>")), "table", [])

EX["number-params"] = ('''<Order>
  <?xmlperm mutator="number" type="integer" min-exclusive="0" max-inclusive="99" mode="boundary, relative"?>
  <Quantity>5</Quantity>
</Order>''', None, "table", [])

EX["regex"] = ('''<Order>
  <?xmlperm mutator="regex" expression="/ //g" expression="#^DE#AT#" expression="/X/Y/"?>
  <IBAN>DE89 3704 0044</IBAN>
</Order>''', None, "table", [])

EX["pattern"] = ('''<Order>
  <?xmlperm mutator="pattern"?>
  <ID>AB123</ID>
</Order>''', schema (root ("Order", "<xs:element name='ID'><xs:simpleType><xs:restriction base='xs:token'><xs:pattern value='[A-Z]{2}[0-9]{3}'/></xs:restriction></xs:simpleType></xs:element>")), "table", [])

EX["pattern-params"] = ('''<Order>
  <?xmlperm mutator="pattern" pattern="[0-9]{4}-[0-9]{2}"?>
  <Period>2024-01</Period>
</Order>''', None, "table", [])

EX["boolean"] = ('''<Order>
  <?xmlperm mutator="boolean"?>
  <Paid>true</Paid>
</Order>''', schema (root ("Order", "<xs:element name='Paid' type='xs:boolean'/>")), "table", [])

EX["enumeration"] = ('''<Order>
  <?xmlperm mutator="enumeration"?>
  <Currency>EUR</Currency>
</Order>''', schema (root ("Order", "<xs:element name='Currency'><xs:simpleType><xs:restriction base='xs:token'>"
  "<xs:enumeration value='EUR'/><xs:enumeration value='USD'/><xs:enumeration value='GBP'/></xs:restriction></xs:simpleType></xs:element>")), "table", [])

EX["enumeration-genericode"] = ('''<Order>
  <?xmlperm mutator="codelist" genericode="currency.gc" mode="valid"?>
  <Currency>EUR</Currency>
  <?xmlperm mutator="enumeration" codes="A;B;C" separator=";" mode="valid"?>
  <Class>A</Class>
</Order>''', None, "table", [])

EX["fixed-default"] = ('''<Order>
  <?xmlperm mutator="fixed-default"?>
  <Version>2.1</Version>
  <?xmlperm mutator="fixed-default" attribute="unit"?>
  <Quantity unit="PCS">5</Quantity>
</Order>''', schema (root ("Order", "<xs:element name='Version' type='xs:string' fixed='2.1' minOccurs='0'/>"
  "<xs:element name='Quantity'><xs:complexType><xs:simpleContent><xs:extension base='xs:integer'>"
  "<xs:attribute name='unit' type='xs:string' default='EA'/></xs:extension></xs:simpleContent></xs:complexType></xs:element>")), "table", [])

EX["datetime"] = ('''<Order>
  <?xmlperm mutator="datetime"?>
  <IssueDate>2024-01-31</IssueDate>
</Order>''', schema (root ("Order", "<xs:element name='IssueDate'><xs:simpleType><xs:restriction base='xs:date'>"
  "<xs:minInclusive value='2024-01-01'/></xs:restriction></xs:simpleType></xs:element>")), "table", [])

EX["datetime-timezone"] = ('''<Order>
  <?xmlperm mutator="datetime" mode="timezone" explicit-timezone="required"?>
  <Created>2024-01-31T10:00:00Z</Created>
  <?xmlperm mutator="datetime" mode="timezone" explicit-timezone="prohibited"?>
  <Time>10:00:00</Time>
</Order>''', None, "table", [])

EX["id-ref"] = ('''<Order>
  <?xmlperm mutator="id-ref" attribute="id"?>
  <Line id="L1"/>
  <Line id="L2"/>
  <?xmlperm mutator="id-ref" attribute="ref"?>
  <Discount ref="L1"/>
</Order>''', schema (root ("Order", "<xs:element name='Line' maxOccurs='unbounded'><xs:complexType><xs:attribute name='id' type='xs:ID'/></xs:complexType></xs:element>"
  "<xs:element name='Discount'><xs:complexType><xs:attribute name='ref' type='xs:IDREF'/></xs:complexType></xs:element>")), "table", [])

EX["unicode-normalization"] = ('''<Order>
  <?xmlperm mutator="unicode-normalization"?>
  <Name>Café ﬁne</Name>
</Order>''', None, "table", [])

EX["char-ref"] = ('''<Order>
  <?xmlperm mutator="char-ref"?>
  <Name>Aé</Name>
</Order>''', None, "table", [])

EX["case"] = ('''<Order>
  <?xmlperm mutator="case"?>
  <Currency>Eur</Currency>
</Order>''', schema (root ("Order", "<xs:element name='Currency'><xs:simpleType><xs:restriction base='xs:token'>"
  "<xs:enumeration value='EUR'/><xs:enumeration value='Eur'/></xs:restriction></xs:simpleType></xs:element>")), "table", [])

EX["chars"] = ('''<Order>
  <?xmlperm mutator="chars"?>
  <Name>ACME</Name>
</Order>''', None, "table", [])

EX["to-cdata"] = ('''<Order>
  <?xmlperm mutator="to-cdata"?>
  <Note>a &lt; b</Note>
</Order>''', None, "table", [])

EX["to-text"] = ('''<Order>
  <?xmlperm mutator="to-text"?>
  <Note><![CDATA[a < b]]></Note>
</Order>''', None, "table", [])

EX["split-cdata"] = ('''<Order>
  <?xmlperm mutator="split-cdata" at="1, 3"?>
  <Note><![CDATA[a < b]]></Note>
</Order>''', None, "table", [])

EX["split-text"] = ('''<Order>
  <?xmlperm mutator="split-text"?>
  <Name>ACME</Name>
</Order>''', None, "table", [])

EX["duplicate"] = ('''<Order>
  <?xmlperm mutator="duplicate" count="1, 2"?>
  <Line>1</Line>
</Order>''', schema (root ("Order", "<xs:element name='Line' type='xs:integer' maxOccurs='2'/>")), "doc", [])

EX["occurrence"] = ('''<Order>
  <?xmlperm mutator="occurrence"?>
  <Line>1</Line>
  <Line>2</Line>
</Order>''', schema (root ("Order", "<xs:element name='Line' type='xs:integer' minOccurs='1' maxOccurs='3'/>")), "doc", [])

EX["nil"] = ('''<Order xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
  <?xmlperm mutator="nil"?>
  <Note>Urgent</Note>
  <?xmlperm mutator="nil"?>
  <ID>A1</ID>
</Order>''', schema (root ("Order", "<xs:element name='Note' type='xs:string' nillable='true'/><xs:element name='ID' type='xs:string'/>")), "table", [])

EX["move"] = ('''<Order>
  <ID>A1</ID>
  <Date>2024-01-31</Date>
  <?xmlperm mutator="move"?>
  <Note>Urgent</Note>
  <Total>10</Total>
</Order>''', schema (root ("Order", "<xs:element name='ID' type='xs:string'/><xs:element name='Date' type='xs:date'/><xs:element name='Note' type='xs:string'/><xs:element name='Total' type='xs:decimal'/>")), "doc", [])

EX["reorder"] = ('''<?xmlperm mutator="reorder"?>
<Order>
  <ID>A1</ID>
  <Date>2024-01-31</Date>
  <Note>Urgent</Note>
</Order>''', schema (root ("Order", "<xs:element name='ID' type='xs:string'/><xs:element name='Date' type='xs:date'/><xs:element name='Note' type='xs:string'/>")), "doc", [])

EX["namespace"] = ('''<o:Order xmlns:o="urn:order">
  <?xmlperm mutator="namespace"?>
  <o:ID>A1</o:ID>
</o:Order>''', "<xs:schema " + XS + " targetNamespace='urn:order' elementFormDefault='qualified'>" + root ("Order", "<xs:element name='ID' type='xs:string'/>") + "</xs:schema>", "doc", [])

EX["xsi-type"] = ('''<Order>
  <?xmlperm mutator="xsi-type"?>
  <Seller><Name>ACME</Name></Seller>
</Order>''', schema ("<xs:complexType name='Party'><xs:sequence><xs:element name='Name' type='xs:string'/></xs:sequence></xs:complexType>"
  "<xs:complexType name='TaxParty'><xs:complexContent><xs:extension base='Party'><xs:sequence><xs:element name='TaxID' type='xs:string' minOccurs='0'/></xs:sequence></xs:extension></xs:complexContent></xs:complexType>"
  "<xs:complexType name='AbstractParty' abstract='true'><xs:complexContent><xs:extension base='Party'/></xs:complexContent></xs:complexType>"
  + root ("Order", "<xs:element name='Seller' type='Party'/>")), "table", [])

EX["xsi-type-params"] = ('''<Order xmlns:xs="http://www.w3.org/2001/XMLSchema">
  <?xmlperm mutator="xsi-type" types="xs:string, xs:token"?>
  <Name>ACME</Name>
</Order>''', None, "table", [])

EX["attribute-order"] = ('''<Order>
  <?xmlperm mutator="attribute-order"?>
  <Amount a="1" b="2" c="3">100</Amount>
</Order>''', None, "table", [])

EX["xml-attributes"] = ('''<Order>
  <?xmlperm mutator="xml-attributes"?>
  <Note>Urgent</Note>
</Order>''', None, "table", [])

EX["rename"] = ('''<Order xmlns:x="urn:x">
  <?xmlperm mutator="rename" name="Remark, x:Remark" namespace="urn:other" no-namespace="true"?>
  <x:Note>Urgent</x:Note>
</Order>''', None, "table", [])

EX["insert"] = ('''<Order>
  <?xmlperm mutator="insert" xml="<Extra/>" position="before, after, first-child, last-child"?>
  <Note>Urgent</Note>
</Order>''', None, "doc", [])

EX["insert-attribute"] = ('''<Order>
  <?xmlperm mutator="insert" attribute="lang" value="en" value="xx"?>
  <Text>Hello</Text>
</Order>''', None, "table", [])

EX["replace"] = ('''<Order>
  <?xmlperm mutator="replace" xml="<Remark>Urgent</Remark>" xml="<!-- removed -->"?>
  <Note>Urgent</Note>
</Order>''', None, "table", [])

EX["wrap"] = ('''<Order>
  <?xmlperm mutator="wrap" name="Notes"?>
  <Note>Urgent</Note>
</Order>''', None, "table", [])

EX["nesting"] = ('''<Order>
  <?xmlperm mutator="nesting" depths="3"?>
  <Note>Urgent</Note>
</Order>''', None, "doc", [])

EX["unwrap"] = ('''<Order>
  <?xmlperm mutator="unwrap"?>
  <Notes><Note>Urgent</Note></Notes>
</Order>''', None, "table", [])

EX["alternative"] = ('''<Order>
  <?xmlperm mutator="alternative"?>
  <Party>
    <!--<Person>Jane</Person>-->
    <!--<Company>ACME</Company>-->
  </Party>
</Order>''', None, "doc", [])

EX["doctype"] = ('''<?xmlperm mutator="doctype"?>
<Order>
  <ID>A1</ID>
</Order>''', None, "head", [])

EX["xml-declaration"] = ('''<?xmlperm mutator="xml-declaration"?>
<Order>
  <ID>A1</ID>
</Order>''', None, "head", [])

EX["encoding"] = ('''<?xmlperm mutator="encoding"?>
<Order>
  <Name>Café</Name>
</Order>''', None, "full", [])
