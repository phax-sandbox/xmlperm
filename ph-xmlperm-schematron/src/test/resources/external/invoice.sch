<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <pattern>
    <rule context="Invoice">
      <assert id="BR-01" test="ID" flag="fatal">An invoice must have an ID</assert>
      <assert id="BR-02" test="not(Amount) or number(Amount) &gt;= 0" flag="fatal">The amount must not be negative</assert>
      <report id="INFO-01" test="Note" flag="warning">The invoice has a note</report>
    </rule>
  </pattern>
</schema>
