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
package com.helger.xmlperm.xsd;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Random;

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Element;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashMap;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedMap;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.phoxtrot.xsd.EXsdCompositor;
import com.helger.phoxtrot.xsd.EXsdContentKind;
import com.helger.phoxtrot.xsd.EXsdUse;
import com.helger.phoxtrot.xsd.EXsdVariety;
import com.helger.phoxtrot.xsd.IXsdTypeDefinitionView;
import com.helger.phoxtrot.xsd.XsdAttributeUseView;
import com.helger.phoxtrot.xsd.XsdComplexTypeView;
import com.helger.phoxtrot.xsd.XsdElementView;
import com.helger.phoxtrot.xsd.XsdFacetsView;
import com.helger.phoxtrot.xsd.XsdModelGroupView;
import com.helger.phoxtrot.xsd.XsdName;
import com.helger.phoxtrot.xsd.XsdParticleView;
import com.helger.phoxtrot.xsd.XsdSchema;
import com.helger.phoxtrot.xsd.XsdSimpleTypeView;
import com.helger.phoxtrot.xsd.XsdWildcardView;

/**
 * Builds the smallest XML fragment for an element declaration of an XML Schema 1.0: the required
 * attributes and child elements (each <code>minOccurs</code> times), the first choice alternative
 * that can be built, and for every simple type a value that the type accepts. A path of descendant
 * elements (and an attribute of the last one) can be forced into the fragment, for example to create
 * the content that an absence rule of a Schematron forbids.
 * <p>
 * Not supported - the build fails or the fragment may be schema-invalid, so the caller must validate
 * the document it inserts the fragment into:
 * <ul>
 * <li>XML Schema 1.1 (assertions, conditional type assignment, open content, ...)</li>
 * <li>Identity constraints (<code>xs:key</code>, <code>xs:keyref</code>, <code>xs:unique</code>)
 * are not considered</li>
 * <li>Abstract complex types (they need <code>xsi:type</code>)</li>
 * <li>A forced element that is only allowed as a member of a substitution group or by a
 * wildcard</li>
 * <li>Required wildcards with <code>processContents="strict"</code></li>
 * <li>Values of the types <code>IDREF</code>, <code>IDREFS</code>, <code>ENTITY</code>,
 * <code>ENTITIES</code>, <code>NOTATION</code> and <code>QName</code></li>
 * <li>Elements without namespace where a default namespace is in scope</li>
 * <li>Required content nested deeper than {@value #MAX_DEPTH} levels (e.g. required
 * recursion)</li>
 * </ul>
 * Patterns are only known if the schema was compiled with
 * <code>XsdCompileOptions.setKeepDocumentation (true)</code> (see
 * {@link XmlPermXsdValidator#createFromFiles(java.util.List, com.helger.phoxtrot.xpath.context.EXsdVersion)}).
 * An instance is not thread-safe; it can build any number of fragments one after the other.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class XmlPermXsdInstanceBuilder
{
  /** The maximum nesting of required content */
  public static final int MAX_DEPTH = 32;

  /** The namespace of the elements created for required wildcards */
  public static final String WILDCARD_NAMESPACE = "urn:xmlperm:wildcard";

  private static final String WILDCARD_LOCAL_NAME = "XmlPermWildcard";

  /** Values tried for every simple type, in this order - the first one the type accepts is taken */
  private static final String [] GENERIC_VALUES = { "1",
                                                    "0",
                                                    "-1",
                                                    "x",
                                                    "true",
                                                    "2026-01-01",
                                                    "2026-01-01T00:00:00",
                                                    "00:00:00",
                                                    "2026",
                                                    "2026-01",
                                                    "--01-01",
                                                    "--01",
                                                    "---01",
                                                    "P1D",
                                                    "00",
                                                    "AA==",
                                                    "en",
                                                    "urn:x" };

  private static final ICommonsOrderedSet <String> UNSUPPORTED_TYPES = new CommonsLinkedHashSet <> ("IDREF",
                                                                                                    "IDREFS",
                                                                                                    "ENTITY",
                                                                                                    "ENTITIES",
                                                                                                    "NOTATION",
                                                                                                    "QName");

  /** The path that is forced into a fragment. */
  private static final class Forced
  {
    private final XsdName m_aName;
    private final List <XsdName> m_aRest;
    private final XsdName m_aAttribute;
    private boolean m_bDone;

    Forced (@NonNull final XsdName aName, @NonNull final List <XsdName> aRest, @Nullable final XsdName aAttribute)
    {
      m_aName = aName;
      m_aRest = aRest;
      m_aAttribute = aAttribute;
    }
  }

  private final XsdSchema m_aSchema;
  private final Element m_aScope;
  private final ICommonsOrderedMap <String, String> m_aDeclared = new CommonsLinkedHashMap <> ();
  private String m_sError;
  private int m_nNextID = 1;

  /**
   * Constructor.
   *
   * @param aSchema
   *        The compiled schema. May not be <code>null</code>.
   * @param aScope
   *        The element whose namespace declarations are in scope where the fragment is used, so that
   *        their prefixes are reused. Other namespaces are declared on the fragment. May be
   *        <code>null</code> if no namespaces are in scope.
   */
  public XmlPermXsdInstanceBuilder (@NonNull final XsdSchema aSchema, @Nullable final Element aScope)
  {
    ValueEnforcer.notNull (aSchema, "Schema");
    m_aSchema = aSchema;
    m_aScope = aScope;
  }

  private boolean _fail (@NonNull final String sError)
  {
    if (m_sError == null)
      m_sError = sError;
    return false;
  }

  @NonNull
  private static String _getDisplayName (@NonNull final XsdName aName)
  {
    return aName.space ().isEmpty () ? aName.local () : "{" + aName.space () + "}" + aName.local ();
  }

  @NonNull
  private static String _escape (@NonNull final String sValue)
  {
    final StringBuilder aSB = new StringBuilder (sValue.length ());
    for (final char c : sValue.toCharArray ())
      switch (c)
      {
        case '&' -> aSB.append ("&amp;");
        case '<' -> aSB.append ("&lt;");
        case '>' -> aSB.append ("&gt;");
        case '"' -> aSB.append ("&quot;");
        case '\'' -> aSB.append ("&apos;");
        default -> aSB.append (c);
      }
    return aSB.toString ();
  }

  private boolean _isPrefixInScope (@NonNull final String sPrefix)
  {
    return m_aDeclared.containsValue (sPrefix) || (m_aScope != null && m_aScope.lookupNamespaceURI (sPrefix) != null);
  }

  /**
   * @return The prefix of a namespace (not the empty one) that can be used for attributes: from the
   *         fragment, from the scope, or newly declared on the fragment.
   */
  @NonNull
  private String _getNonDefaultPrefix (@NonNull final String sNamespace)
  {
    final String sDeclared = m_aDeclared.get (sNamespace);
    if (sDeclared != null && !sDeclared.isEmpty ())
      return sDeclared;
    final String sInScope = m_aScope == null ? null : m_aScope.lookupPrefix (sNamespace);
    if (sInScope != null)
      return sInScope;
    int nIndex = m_aDeclared.size () + 1;
    while (_isPrefixInScope ("ns" + nIndex))
      nIndex++;
    final String ret = "ns" + nIndex;
    m_aDeclared.put (sNamespace, ret);
    return ret;
  }

  /**
   * @return The qualified name of an element, <code>null</code> if it cannot be written.
   */
  @Nullable
  private String _getElementName (@NonNull final XsdName aName)
  {
    final String sNamespace = aName.space ();
    if (sNamespace.isEmpty ())
    {
      final String sDefault = m_aScope == null ? null : m_aScope.lookupNamespaceURI (null);
      if (sDefault != null && !sDefault.isEmpty ())
      {
        _fail ("The element '" + aName.local () + "' has no namespace, but the default namespace '" + sDefault + "' is in scope");
        return null;
      }
      return aName.local ();
    }
    if (m_aScope != null && m_aScope.isDefaultNamespace (sNamespace) && !m_aDeclared.containsKey (sNamespace))
      return aName.local ();
    return _getNonDefaultPrefix (sNamespace) + ':' + aName.local ();
  }

  @NonNull
  private String _getAttributeName (@NonNull final XsdName aName)
  {
    final String sNamespace = aName.space ();
    if (sNamespace.isEmpty ())
      return aName.local ();
    if (XMLConstants.XML_NS_URI.equals (sNamespace))
      return XMLConstants.XML_NS_PREFIX + ':' + aName.local ();
    return _getNonDefaultPrefix (sNamespace) + ':' + aName.local ();
  }

  private static void _addShifted (@Nullable final String sBound, @NonNull final BigDecimal aDelta, @NonNull final ICommonsOrderedSet <String> aValues)
  {
    if (sBound != null)
      try
      {
        aValues.add (new BigDecimal (sBound).add (aDelta).toPlainString ());
      }
      catch (final NumberFormatException ex)
      {
        // Not a number - e.g. a date
      }
  }

  private static void _addBoundaryValues (@NonNull final XsdFacetsView aFacets, @NonNull final ICommonsOrderedSet <String> aValues)
  {
    if (aFacets.minInclusive () != null)
      aValues.add (aFacets.minInclusive ());
    if (aFacets.maxInclusive () != null)
      aValues.add (aFacets.maxInclusive ());
    _addShifted (aFacets.minExclusive (), BigDecimal.ONE, aValues);
    _addShifted (aFacets.maxExclusive (), BigDecimal.ONE.negate (), aValues);
  }

  private static void _addPatternValues (@NonNull final XsdFacetsView aFacets, @NonNull final ICommonsOrderedSet <String> aValues)
  {
    // The patterns of the nearest restriction step; a value must match one of them
    final ICommonsList <String> aPatterns = aFacets.patterns ().getFirstOrNull ();
    if (aPatterns != null)
      for (final String sPattern : aPatterns)
        try
        {
          for (final XsdRegexGenerator.EMode eMode : XsdRegexGenerator.EMode.values ())
          {
            final String sValue = XsdRegexGenerator.parse (sPattern, new Random (0)).generate (eMode, null);
            if (sValue != null)
              aValues.add (sValue);
          }
        }
        catch (final IllegalArgumentException ex)
        {
          // A pattern the generator cannot parse
        }
  }

  /**
   * @return A value that the simple type accepts, <code>null</code> if none was found.
   */
  @Nullable
  private String _getSampleValue (@NonNull final XsdSimpleTypeView aType, @Nullable final String sFixed, @Nullable final String sDefault)
  {
    if (sFixed != null)
      return sFixed;
    final String sBuiltin = aType.getBuiltinBase ().local ();
    if (UNSUPPORTED_TYPES.contains (sBuiltin))
    {
      _fail ("Values of the type '" + sBuiltin + "' are not supported");
      return null;
    }

    final ICommonsOrderedSet <String> aValues = new CommonsLinkedHashSet <> ();
    if (sDefault != null)
      aValues.add (sDefault);
    aValues.addAll (aType.getEnumeration ());
    if ("ID".equals (sBuiltin))
      aValues.add ("xmlperm-id-" + m_nNextID++);
    if (aType.getVariety () == EXsdVariety.LIST && aType.getItemType () != null)
    {
      final String sItem = _getSampleValue (aType.getItemType (), null, null);
      if (sItem != null)
        aValues.add (sItem);
    }
    if (aType.getVariety () == EXsdVariety.UNION)
      for (final XsdSimpleTypeView aMember : aType.getMemberTypes ())
      {
        final String sMember = _getSampleValue (aMember, null, null);
        if (sMember != null)
          aValues.add (sMember);
      }
    final XsdFacetsView aFacets = aType.getEffectiveFacets ();
    _addBoundaryValues (aFacets, aValues);
    _addPatternValues (aFacets, aValues);
    final Integer aLength = aFacets.length () != null ? aFacets.length () : aFacets.minLength ();
    if (aLength != null && aLength.intValue () > 1)
    {
      aValues.add ("x".repeat (aLength.intValue ()));
      aValues.add ("1".repeat (aLength.intValue ()));
    }

    for (final String sValue : GENERIC_VALUES)
      aValues.add (sValue);
    for (final String sValue : aValues)
      if (aType.isValidValue (sValue))
        return sValue;
    _fail ("No value was found for the simple type '" + _getDisplayName (aType.getName ()) + "'");
    return null;
  }

  private static boolean _containsElementRecursive (@NonNull final XsdParticleView aParticle, @NonNull final XsdName aName)
  {
    if (aParticle.maxOccurs () == 0)
      return false;
    return switch (aParticle.term ())
    {
      case final XsdElementView aElement -> aElement.getName ().equals (aName);
      case final XsdModelGroupView aGroup -> aGroup.particles ().containsAny (x -> _containsElementRecursive (x, aName));
      default -> false;
    };
  }

  private boolean _appendWildcard (@NonNull final XsdWildcardView aWildcard, final int nCount, @NonNull final StringBuilder aSB)
  {
    if ("strict".equals (aWildcard.processContents ()))
      return _fail ("A required wildcard with processContents 'strict' is not supported");
    String sNamespace = WILDCARD_NAMESPACE;
    if ("list".equals (aWildcard.mode ()))
    {
      sNamespace = aWildcard.namespaces ().findFirst (x -> !x.isEmpty ());
      if (sNamespace == null)
        sNamespace = "";
    }
    final String sName = _getElementName (new XsdName (sNamespace, WILDCARD_LOCAL_NAME));
    if (sName == null)
      return false;
    for (int i = 0; i < nCount; ++i)
      aSB.append ('<').append (sName).append ("/>");
    return true;
  }

  private boolean _appendParticleRecursive (@NonNull final XsdParticleView aParticle,
                                            @Nullable final Forced aForced,
                                            final int nDepth,
                                            @NonNull final StringBuilder aSB)
  {
    final boolean bForce = aForced != null && !aForced.m_bDone && _containsElementRecursive (aParticle, aForced.m_aName);
    final int nCount = Math.max (aParticle.minOccurs (), bForce ? 1 : 0);
    switch (aParticle.term ())
    {
      case final XsdElementView aElement:
        for (int i = 0; i < nCount; ++i)
          if (i == 0 && bForce)
          {
            aForced.m_bDone = true;
            if (!_appendElementRecursive (aElement, aForced.m_aRest, aForced.m_aAttribute, nDepth + 1, aSB))
              return false;
          }
          else
            if (!_appendElementRecursive (aElement, List.of (), null, nDepth + 1, aSB))
              return false;
        return true;
      case final XsdModelGroupView aGroup:
        for (int i = 0; i < nCount; ++i)
        {
          final Forced aGroupForced = i == 0 ? aForced : null;
          if (aGroup.compositor () == EXsdCompositor.CHOICE)
          {
            // The first alternative that can be built - the one with the forced element if there is one
            boolean bBuilt = false;
            for (final XsdParticleView aAlternative : aGroup.particles ())
            {
              if (i == 0 && bForce && !_containsElementRecursive (aAlternative, aForced.m_aName))
                continue;
              final StringBuilder aAltSB = new StringBuilder ();
              final String sErrorBefore = m_sError;
              if (_appendParticleRecursive (aAlternative, aGroupForced, nDepth, aAltSB))
              {
                aSB.append (aAltSB);
                bBuilt = true;
                break;
              }
              // Try the next alternative
              m_sError = sErrorBefore;
            }
            if (!bBuilt)
              return _fail ("No alternative of a choice can be built");
          }
          else
            for (final XsdParticleView aChild : aGroup.particles ())
              if (!_appendParticleRecursive (aChild, aGroupForced, nDepth, aSB))
                return false;
        }
        return true;
      case final XsdWildcardView aWildcard:
        return nCount == 0 || _appendWildcard (aWildcard, nCount, aSB);
      default:
        return _fail ("Unknown particle term " + aParticle.term ());
    }
  }

  private boolean _appendElementRecursive (@NonNull final XsdElementView aDecl,
                                           @NonNull final List <XsdName> aForcedPath,
                                           @Nullable final XsdName aForcedAttribute,
                                           final int nDepth,
                                           @NonNull final StringBuilder aSB)
  {
    if (nDepth > MAX_DEPTH)
      return _fail ("The required content is nested deeper than " + MAX_DEPTH + " levels");
    XsdElementView aElement = aDecl;
    if (aElement.isAbstract ())
    {
      // The first member of the substitution group that is not abstract
      aElement = m_aSchema.getView ().getAllSubstitutionMembers (aDecl.getName ()).findFirst (x -> !x.isAbstract ());
      if (aElement == null)
        return _fail ("The abstract element '" + _getDisplayName (aDecl.getName ()) + "' has no member that can be used");
    }
    final String sName = _getElementName (aElement.getName ());
    if (sName == null)
      return false;
    final IXsdTypeDefinitionView aType = aElement.getType ();

    aSB.append ('<').append (sName);
    // The forced attribute belongs to the last element of the forced path
    final XsdName aOwnAttribute = aForcedPath.isEmpty () ? aForcedAttribute : null;
    boolean bForcedAttributeDone = aOwnAttribute == null;
    if (aType instanceof final XsdComplexTypeView aComplex)
      for (final XsdAttributeUseView aUse : aComplex.getAttributes ())
      {
        final boolean bForced = aUse.name ().equals (aOwnAttribute);
        if (aUse.use () == EXsdUse.PROHIBITED)
          continue;
        if (aUse.use () != EXsdUse.REQUIRED && !bForced)
          continue;
        if (aUse.type () == null)
          return _fail ("The attribute '" + _getDisplayName (aUse.name ()) + "' has no type");
        final String sValue = _getSampleValue (aUse.type (), aUse.fixedValue (), aUse.defaultValue ());
        if (sValue == null)
          return false;
        aSB.append (' ').append (_getAttributeName (aUse.name ())).append ("=\"").append (_escape (sValue)).append ('"');
        if (bForced)
          bForcedAttributeDone = true;
      }
    if (!bForcedAttributeDone)
      return _fail ("The attribute '" +
                    _getDisplayName (aOwnAttribute) +
                    "' is not declared for the element '" +
                    _getDisplayName (aElement.getName ()) +
                    "'");

    final StringBuilder aContent = new StringBuilder ();
    final Forced aForced = aForcedPath.isEmpty () ? null
                                                  : new Forced (aForcedPath.get (0), aForcedPath.subList (1, aForcedPath.size ()), aForcedAttribute);
    if (aType instanceof final XsdSimpleTypeView aSimple)
    {
      final String sValue = _getSampleValue (aSimple, aElement.getFixed (), aElement.getDefault ());
      if (sValue == null)
        return false;
      aContent.append (_escape (sValue));
    }
    else
      if (aType instanceof final XsdComplexTypeView aComplex)
      {
        if (aComplex.getContentKind () == EXsdContentKind.SIMPLE)
        {
          final XsdSimpleTypeView aSimpleContent = aComplex.getSimpleContent ();
          final String sValue = aSimpleContent == null ? "" : _getSampleValue (aSimpleContent, aElement.getFixed (), aElement.getDefault ());
          if (sValue == null)
            return false;
          aContent.append (_escape (sValue));
        }
        else
        {
          final XsdParticleView aModel = aComplex.getContentModel ();
          if (aModel != null && !_appendParticleRecursive (aModel, aForced, nDepth, aContent))
            return false;
        }
      }
    if (aForced != null && !aForced.m_bDone)
      return _fail ("The element '" +
                    _getDisplayName (aForced.m_aName) +
                    "' is not declared in the content of '" +
                    _getDisplayName (aElement.getName ()) +
                    "'");
    if (aContent.isEmpty ())
      aSB.append ("/>");
    else
      aSB.append ('>').append (aContent).append ("</").append (sName).append ('>');
    return true;
  }

  /**
   * Build the smallest fragment of an element declaration.
   *
   * @param aDecl
   *        The element declaration. May not be <code>null</code>.
   * @param aForcedPath
   *        The names of descendant elements that must be contained, each a child of the previous one.
   *        May be empty but not <code>null</code>.
   * @param aForcedAttribute
   *        An attribute that the last element of the path (or the element itself if the path is
   *        empty) must have. May be <code>null</code>.
   * @return The fragment, with the declarations of the namespaces that are not in scope, or
   *         <code>null</code> if it cannot be built - see {@link #getError()}.
   */
  @Nullable
  public String buildElement (@NonNull final XsdElementView aDecl,
                              @NonNull final List <XsdName> aForcedPath,
                              @Nullable final XsdName aForcedAttribute)
  {
    ValueEnforcer.notNull (aDecl, "Decl");
    ValueEnforcer.notNull (aForcedPath, "ForcedPath");
    m_aDeclared.clear ();
    m_sError = null;
    final StringBuilder aSB = new StringBuilder ();
    if (!_appendElementRecursive (aDecl, aForcedPath, aForcedAttribute, 0, aSB))
      return null;
    if (m_aDeclared.isNotEmpty ())
    {
      // Declare the namespaces on the root element: after its name
      int nEnd = 1;
      while (nEnd < aSB.length () && " />".indexOf (aSB.charAt (nEnd)) < 0)
        nEnd++;
      final StringBuilder aDecls = new StringBuilder ();
      for (final Map.Entry <String, String> aEntry : m_aDeclared.entrySet ())
        aDecls.append (" xmlns:").append (aEntry.getValue ()).append ("=\"").append (_escape (aEntry.getKey ())).append ('"');
      aSB.insert (nEnd, aDecls);
    }
    return aSB.toString ();
  }

  /**
   * Find a value for an attribute or a simple content.
   *
   * @param aType
   *        The simple type. May not be <code>null</code>.
   * @param sFixed
   *        The fixed value. May be <code>null</code>.
   * @param sDefault
   *        The default value, preferred if the type accepts it. May be <code>null</code>.
   * @return A value that the type accepts, or <code>null</code> if none was found - see
   *         {@link #getError()}.
   */
  @Nullable
  public String getSampleValue (@NonNull final XsdSimpleTypeView aType, @Nullable final String sFixed, @Nullable final String sDefault)
  {
    ValueEnforcer.notNull (aType, "Type");
    m_sError = null;
    return _getSampleValue (aType, sFixed, sDefault);
  }

  /**
   * @return The reason why the last build failed, <code>null</code> if it did not fail.
   */
  @Nullable
  public String getError ()
  {
    return m_sError;
  }

  @Nullable
  private static XsdElementView _findElementRecursive (@NonNull final XsdParticleView aParticle, @NonNull final XsdName aName)
  {
    if (aParticle.maxOccurs () == 0)
      return null;
    return switch (aParticle.term ())
    {
      case final XsdElementView aElement -> aElement.getName ().equals (aName) ? aElement : null;
      case final XsdModelGroupView aGroup -> {
        for (final XsdParticleView aChild : aGroup.particles ())
        {
          final XsdElementView aFound = _findElementRecursive (aChild, aName);
          if (aFound != null)
            yield aFound;
        }
        yield null;
      }
      default -> null;
    };
  }

  /**
   * Find the declaration of a child element in the content model of a complex type.
   *
   * @param aParent
   *        The type of the parent element. May not be <code>null</code>.
   * @param aName
   *        The name of the child element. May not be <code>null</code>.
   * @return The declaration, or <code>null</code> if the content model does not declare it (wildcards
   *         and substitution groups are not considered).
   */
  @Nullable
  public static XsdElementView findChildDeclaration (@NonNull final XsdComplexTypeView aParent, @NonNull final XsdName aName)
  {
    final XsdParticleView aModel = aParent.getContentModel ();
    return aModel == null ? null : _findElementRecursive (aModel, aName);
  }

  private static void _collectElementNamesRecursive (@NonNull final XsdParticleView aParticle,
                                                     @NonNull final ICommonsOrderedSet <XsdName> aNames)
  {
    switch (aParticle.term ())
    {
      case final XsdElementView aElement -> aNames.add (aElement.getName ());
      case final XsdModelGroupView aGroup -> {
        for (final XsdParticleView aChild : aGroup.particles ())
          _collectElementNamesRecursive (aChild, aNames);
      }
      default -> {
        // Wildcards have no name
      }
    }
  }

  /**
   * Get the names of the child elements of a complex type in the order of the content model, the
   * first occurrence counts. In a sequence a new child element is inserted before the first existing
   * child whose name comes later.
   *
   * @param aParent
   *        The type of the parent element. May not be <code>null</code>.
   * @return The names in the order of the content model. Never <code>null</code>.
   */
  @NonNull
  public static ICommonsList <XsdName> getChildElementOrder (@NonNull final XsdComplexTypeView aParent)
  {
    final ICommonsOrderedSet <XsdName> aNames = new CommonsLinkedHashSet <> ();
    final XsdParticleView aModel = aParent.getContentModel ();
    if (aModel != null)
      _collectElementNamesRecursive (aModel, aNames);
    return new CommonsArrayList <> (aNames);
  }
}
