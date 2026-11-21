<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:test"/>
  <pattern>
    <rule context="t:Doc">
      <assert id="DOC-01" test="t:ID" flag="fatal">A document must have an ID</assert>
      <assert id="DOC-02" test="number(t:Amount) &gt; 0" flag="fatal">The amount must be positive</assert>
    </rule>
  </pattern>
</schema>
