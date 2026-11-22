<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:test"/>
  <ns prefix="xs" uri="http://www.w3.org/2001/XMLSchema"/>
  <pattern>
    <rule context="t:Doc">
      <assert id="DOC-01" test="t:ID" flag="fatal">A document must have an ID</assert>
      <!-- A dynamic error if the amount or the note is no decimal -->
      <assert id="DOC-02" test="xs:decimal(t:Amount) gt 0" flag="fatal">The amount must be positive</assert>
      <assert id="DOC-03" test="not(t:Note) or xs:decimal(t:Note) ge 0" flag="fatal">The note must be a number</assert>
    </rule>
  </pattern>
</schema>
