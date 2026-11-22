<?xml version="1.0" encoding="UTF-8"?>
<schema xmlns="http://purl.oclc.org/dsdl/schematron" queryBinding="xslt2">
  <ns prefix="t" uri="urn:test"/>
  <pattern>
    <rule context="t:Doc">
      <assert id="DOC-01" test="exists(t:Note)">A note is required</assert>
      <assert id="DOC-02" test="t:Amount &gt;= 0">The amount must not be negative</assert>
      <assert id="DOC-03" test="t:ID = '1' or t:Note">Not supported</assert>
    </rule>
  </pattern>
</schema>
