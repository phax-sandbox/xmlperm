<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="o" uri="urn:example:order"/>
  <ns prefix="xs" uri="http://www.w3.org/2001/XMLSchema"/>
  <pattern id="order">
    <rule context="o:Order">
      <assert id="ORD-01" test="exists(o:Buyer)">An order must have a buyer</assert>
      <assert id="ORD-02" test="contains(' EUR USD ', concat(' ', normalize-space(o:Currency), ' '))">The currency must be EUR or USD</assert>
      <assert id="ORD-03" test="xs:decimal(o:Total) = sum(o:Line/xs:decimal(o:Amount))">The total must be the sum of the line amounts</assert>
      <assert id="ORD-04" test="not(o:Discount)">Discounts are not supported</assert>
      <assert id="ORD-05" test="not(o:Buyer/o:Email)">The buyer e-mail must not be sent</assert>
      <assert id="ORD-06" test="not(o:Note) or string-length(o:Note) &lt;= 20">A note has at most 20 characters</assert>
    </rule>
    <rule context="o:Order">
      <assert id="ORD-07" test="count(o:Line) &lt;= 100">At most 100 lines</assert>
    </rule>
  </pattern>
  <pattern id="line">
    <rule context="o:Line">
      <assert id="ORD-08" test="xs:decimal(o:Qty) &gt;= 0">The quantity must be positive</assert>
      <assert id="ORD-09" test="normalize-space(o:Amount) != ''">The amount must not be empty</assert>
    </rule>
  </pattern>
</schema>
