/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlperm.report;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xml.microdom.IMicroDocument;
import com.helger.xml.microdom.IMicroElement;
import com.helger.xml.microdom.MicroDocument;
import com.helger.xml.microdom.serialize.MicroWriter;
import com.helger.xml.serialize.write.IXMLWriterSettings;
import com.helger.xml.serialize.write.XMLWriterSettings;

/**
 * Writes an {@link XmlPermReport} as XML in the namespace {@link CXmlPermReport#NAMESPACE_URI},
 * valid against the schema {@link CXmlPermReport#XSD_PATH}. Scalar values are attributes, lists are
 * repeated child elements; optional values are omitted when not set, <code>false</code> flags too.
 *
 * @author Philip Helger
 */
@Immutable
public final class XmlPermReportXmlWriter
{
  private static final String NS = CXmlPermReport.NAMESPACE_URI;

  private XmlPermReportXmlWriter ()
  {}

  private static void _setIfNotNull (@NonNull final IMicroElement aElement,
                                     @NonNull final String sName,
                                     @Nullable final Object aValue)
  {
    if (aValue != null)
      aElement.setAttribute (sName, aValue.toString ());
  }

  private static void _appendSettings (@NonNull final IMicroElement aParent,
                                       final XmlPermReport.@NonNull Settings aSettings)
  {
    final IMicroElement eSettings = aParent.addElementNS (NS, "settings");
    _setIfNotNull (eSettings, "seed", aSettings.seed ());
    eSettings.setAttribute ("combine", aSettings.combine ());
    _setIfNotNull (eSettings, "maxCombinations", aSettings.maxCombinations ());
    if (aSettings.schema () != null)
    {
      eSettings.setAttribute ("xsdVersion", aSettings.schema ().version ());
      for (final String sFile : aSettings.schema ().files ())
        eSettings.addElementNS (NS, "xsd").addText (sFile);
    }
    if (aSettings.schematron () != null)
    {
      final IMicroElement eSch = eSettings.addElementNS (NS, "schematron")
                                          .setAttribute ("converter", aSettings.schematron ().converter ());
      for (final String sFile : aSettings.schematron ().files ())
        eSch.addElementNS (NS, "file").addText (sFile);
    }
    for (final String sDir : aSettings.resourceDirectories ())
      eSettings.addElementNS (NS, "resourceDirectory").addText (sDir);
    for (final XmlPermReport.Mutator aMutator : aSettings.mutators ())
    {
      final IMicroElement eMutator = eSettings.addElementNS (NS, "mutator").setAttribute ("name", aMutator.name ());
      for (final String sAlias : aMutator.aliases ())
        eMutator.addElementNS (NS, "alias").addText (sAlias);
    }
  }

  private static void _appendDeclaration (@NonNull final IMicroElement aParent,
                                          final XmlPermReport.@NonNull Declaration aDecl)
  {
    final IMicroElement eDecl = aParent.addElementNS (NS, "declaration");
    eDecl.setAttribute ("index", aDecl.index ());
    _setIfNotNull (eDecl, "line", aDecl.line ());
    eDecl.setAttribute ("pi", aDecl.pi ());
    _setIfNotNull (eDecl, "mutator", aDecl.mutator ());
    _setIfNotNull (eDecl, "id", aDecl.id ());
    _setIfNotNull (eDecl, "description", aDecl.description ());
    eDecl.setAttribute ("schemaExpectation", aDecl.schemaExpectation ().getID ());
    eDecl.setAttribute ("variants", aDecl.variants ());
    for (final XmlPermReport.Parameter aParam : aDecl.parameters ())
    {
      final IMicroElement eParam = eDecl.addElementNS (NS, "parameter").setAttribute ("key", aParam.key ());
      _setIfNotNull (eParam, "value", aParam.value ());
    }
    for (final XmlPermReport.Target aTarget : aDecl.targets ())
      eDecl.addElementNS (NS, "target")
           .setAttribute ("node", aTarget.node ())
           .setAttribute ("variants", aTarget.variants ());
  }

  private static void _appendXsdCheck (@NonNull final IMicroElement aParent,
                                       final XmlPermReport.@NonNull XsdCheck aCheck)
  {
    final IMicroElement eXsd = aParent.addElementNS (NS, "xsd")
                                      .setAttribute ("expected", aCheck.expected ().getID ())
                                      .setAttribute ("verdict", aCheck.verdict ())
                                      .setAttribute ("expectationMet", aCheck.expectationMet ());
    for (final XmlPermReport.XsdError aError : aCheck.errors ())
    {
      final IMicroElement eError = eXsd.addElementNS (NS, "error");
      _setIfNotNull (eError, "line", aError.line ());
      _setIfNotNull (eError, "column", aError.column ());
      _setIfNotNull (eError, "code", aError.code ());
      _setIfNotNull (eError, "path", aError.path ());
      eError.addText (aError.message ());
    }
  }

  private static void _appendSchematronCheck (@NonNull final IMicroElement aParent,
                                              final XmlPermReport.@NonNull SchematronCheck aCheck)
  {
    final IMicroElement eSch = aParent.addElementNS (NS, "schematron")
                                      .setAttribute ("expectationMet", aCheck.expectationMet ());
    if (aCheck.unchanged ())
      eSch.setAttribute ("unchanged", true);
    _setIfNotNull (eSch, "error", aCheck.error ());
    for (final String sID : aCheck.toFire ())
      eSch.addElementNS (NS, "toFire").addText (sID);
    for (final String sID : aCheck.notToFire ())
      eSch.addElementNS (NS, "notToFire").addText (sID);
    for (final XmlPermReport.SchematronRule aRule : aCheck.fired ())
    {
      final IMicroElement eRule = eSch.addElementNS (NS, "fired");
      _setIfNotNull (eRule, "id", aRule.id ());
      if (aRule.report ())
        eRule.setAttribute ("report", true);
      _setIfNotNull (eRule, "flag", aRule.flag ());
      eRule.setAttribute ("location", aRule.location ()).setAttribute ("test", aRule.test ());
      eRule.addText (aRule.text ());
    }
  }

  private static void _appendDocument (@NonNull final IMicroElement aParent, final XmlPermReport.@NonNull Document aDoc)
  {
    final IMicroElement eDoc = aParent.addElementNS (NS, "document")
                                      .setAttribute ("file", aDoc.file ())
                                      .setAttribute ("schemaExpectation", aDoc.schemaExpectation ().getID ());
    _setIfNotNull (eDoc, "schemaExpectationSource", aDoc.getSchemaExpectationSourceID ());
    for (final XmlPermReport.Mutation aMutation : aDoc.mutations ())
    {
      final IMicroElement eMutation = eDoc.addElementNS (NS, "mutation")
                                          .setAttribute ("declaration", aMutation.declaration ())
                                          .setAttribute ("variant", aMutation.variant ())
                                          .setAttribute ("name", aMutation.name ());
      if (aMutation.knownInvalid ())
        eMutation.setAttribute ("knownInvalid", true);
      for (final String sRecomputed : aMutation.recomputed ())
        eMutation.addElementNS (NS, "recomputed").addText (sRecomputed);
    }
    if (aDoc.xsd () != null)
      _appendXsdCheck (eDoc, aDoc.xsd ());
    if (aDoc.schematron () != null)
      _appendSchematronCheck (eDoc, aDoc.schematron ());
  }

  private static void _appendInput (@NonNull final IMicroElement aParent, final XmlPermReport.@NonNull Input aInput)
  {
    final IMicroElement eInput = aParent.addElementNS (NS, "input")
                                        .setAttribute ("file", aInput.getFile ())
                                        .setAttribute ("baseName", aInput.getBaseName ())
                                        .setAttribute ("seed", aInput.getSeed ())
                                        .setAttribute ("seedSource", aInput.getSeedSource ().getID ());
    _setIfNotNull (eInput, "notation", aInput.getNotation ());
    eInput.setAttribute ("xpathVersion", aInput.getXPathVersion ().getID ());
    for (final XmlPermReport.Message aMessage : aInput.getAllMessages ())
    {
      final IMicroElement eMessage = eInput.addElementNS (NS, "message").setAttribute ("level", aMessage.getLevelID ());
      _setIfNotNull (eMessage, "line", aMessage.line ());
      eMessage.addText (aMessage.text ());
    }
    for (final XmlPermReport.Declaration aDecl : aInput.getAllDeclarations ())
      _appendDeclaration (eInput, aDecl);
    if (aInput.getBaseDocument () != null || aInput.getBaseDocumentSchematron () != null)
    {
      final IMicroElement eBase = eInput.addElementNS (NS, "baseDocument");
      if (aInput.getBaseDocument () != null)
        _appendXsdCheck (eBase, aInput.getBaseDocument ());
      if (aInput.getBaseDocumentSchematron () != null)
        _appendSchematronCheck (eBase, aInput.getBaseDocumentSchematron ());
    }
    for (final XmlPermReport.Document aDoc : aInput.getAllDocuments ())
      _appendDocument (eInput, aDoc);
  }

  /**
   * @param aReport
   *        The report. May not be <code>null</code>.
   * @return The report as XML document. Never <code>null</code>.
   */
  @NonNull
  public static IMicroDocument getAsDocument (@NonNull final XmlPermReport aReport)
  {
    final IMicroDocument ret = new MicroDocument ();
    final IMicroElement eRoot = ret.addElementNS (NS, "report").setAttribute ("xmlperm", aReport.getXmlPermVersion ());
    _appendSettings (eRoot, aReport.getSettings ());
    for (final XmlPermReport.Input aInput : aReport.getAllInputs ())
      _appendInput (eRoot, aInput);
    final XmlPermReport.Summary aSummary = aReport.getSummary ();
    eRoot.addElementNS (NS, "summary")
         .setAttribute ("inputs", aSummary.inputs ())
         .setAttribute ("failedInputs", aSummary.failedInputs ())
         .setAttribute ("documents", aSummary.documents ())
         .setAttribute ("expectationsNotMet", aSummary.expectationsNotMet ());
    return ret;
  }

  /**
   * @param aReport
   *        The report. May not be <code>null</code>.
   * @param aSettings
   *        The XML writer settings. May be <code>null</code> for the defaults (UTF-8, indented).
   * @return The report as XML text. Never <code>null</code>.
   */
  @NonNull
  public static String getAsString (@NonNull final XmlPermReport aReport, @Nullable final IXMLWriterSettings aSettings)
  {
    return MicroWriter.getNodeAsString (getAsDocument (aReport),
                                        aSettings != null ? aSettings : XMLWriterSettings.DEFAULT_XML_SETTINGS);
  }
}
