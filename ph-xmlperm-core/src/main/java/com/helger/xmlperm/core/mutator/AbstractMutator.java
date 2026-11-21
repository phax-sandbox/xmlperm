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
package com.helger.xmlperm.core.mutator;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Document;
import org.w3c.dom.Node;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.string.StringParser;
import com.helger.base.tostring.ToStringGenerator;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsLinkedHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsOrderedSet;
import com.helger.xmlperm.api.EMutationTargetType;
import com.helger.xmlperm.api.IMutationContext;
import com.helger.xmlperm.api.IMutationTarget;
import com.helger.xmlperm.api.IMutatorSpi;
import com.helger.xmlperm.api.MutatorParam;

/**
 * Abstract base class for mutators with the static description and common parameter helpers.
 *
 * @author Philip Helger
 */
public abstract class AbstractMutator implements IMutatorSpi
{
  private final String m_sName;
  private final ICommonsList <String> m_aAliases;
  private final String m_sDescription;
  private final Set <EMutationTargetType> m_aTargetTypes;
  private final ICommonsList <MutatorParam> m_aParams;

  /**
   * Constructor
   *
   * @param sName
   *        The mutator name. May neither be <code>null</code> nor empty.
   * @param aAliases
   *        The aliases. May not be <code>null</code>.
   * @param sDescription
   *        The description. May neither be <code>null</code> nor empty.
   * @param aTargetTypes
   *        The supported target types. May neither be <code>null</code> nor empty.
   * @param aParams
   *        The mutator specific parameters. May not be <code>null</code>.
   */
  protected AbstractMutator (@NonNull @Nonempty final String sName,
                             @NonNull final ICommonsList <String> aAliases,
                             @NonNull @Nonempty final String sDescription,
                             @NonNull final Set <EMutationTargetType> aTargetTypes,
                             @NonNull final ICommonsList <MutatorParam> aParams)
  {
    ValueEnforcer.notEmpty (sName, "Name");
    ValueEnforcer.notNull (aAliases, "Aliases");
    ValueEnforcer.notEmpty (sDescription, "Description");
    ValueEnforcer.notEmpty (aTargetTypes, "TargetTypes");
    ValueEnforcer.notNull (aParams, "Params");
    m_sName = sName;
    m_aAliases = aAliases;
    m_sDescription = sDescription;
    m_aTargetTypes = EnumSet.copyOf (aTargetTypes);
    m_aParams = aParams;
  }

  @NonNull
  @Nonempty
  public final String getName ()
  {
    return m_sName;
  }

  @NonNull
  @ReturnsMutableCopy
  public final ICommonsList <String> getAllAliases ()
  {
    return m_aAliases.getClone ();
  }

  @NonNull
  @Nonempty
  public final String getDescription ()
  {
    return m_sDescription;
  }

  @NonNull
  @ReturnsMutableCopy
  public final Set <EMutationTargetType> getAllSupportedTargetTypes ()
  {
    return EnumSet.copyOf (m_aTargetTypes);
  }

  @NonNull
  @ReturnsMutableCopy
  public final ICommonsList <MutatorParam> getAllParams ()
  {
    return m_aParams.getClone ();
  }

  /**
   * @param aTarget
   *        The target to check. May not be <code>null</code>.
   * @return <code>true</code> if the target is the root element of its document.
   */
  protected static boolean isRootElement (@NonNull final IMutationTarget aTarget)
  {
    return aTarget.getType () == EMutationTargetType.ELEMENT && aTarget.getNode ().getParentNode () instanceof Document;
  }

  /**
   * Shorten a value for the use in a variant name.
   *
   * @param sValue
   *        The value. May not be <code>null</code>.
   * @return The value with control characters made visible, at most 40 characters long. Never
   *         <code>null</code>.
   */
  @NonNull
  protected static String getDisplayValue (@NonNull final String sValue)
  {
    final String s = sValue.replace ("\n", "\\n").replace ("\r", "\\r").replace ("\t", "\\t");
    return s.length () <= 40 ? s : s.substring (0, 37) + "...";
  }

  /**
   * Get a list of keywords from a parameter. Values may be comma separated and the key may be
   * repeated. Keywords are case insensitive, duplicates are ignored.
   *
   * @param aCtx
   *        The context for error reporting. May not be <code>null</code>.
   * @param sKey
   *        The parameter key. May not be <code>null</code>.
   * @param aAllowed
   *        The allowed lower case keywords. May not be <code>null</code>.
   * @param aDefault
   *        The keywords to use if the parameter is not present. May not be <code>null</code>.
   * @return The keywords in declaration order, or <code>null</code> if an unknown keyword was used.
   */
  @Nullable
  protected static ICommonsList <String> getKeywords (@NonNull final IMutationContext aCtx,
                                                      @NonNull final String sKey,
                                                      @NonNull final ICommonsList <String> aAllowed,
                                                      @NonNull final ICommonsList <String> aDefault)
  {
    final ICommonsOrderedSet <String> ret = new CommonsLinkedHashSet <> ();
    for (final String sItem : aCtx.getParameters ().getAllSplit (sKey, ",", true))
    {
      final String sKeyword = sItem.toLowerCase (Locale.ROOT);
      if (!aAllowed.contains (sKeyword))
      {
        aCtx.error ("Invalid value '" + sItem + "' of key '" + sKey + "'. Allowed are: " + aAllowed);
        return null;
      }
      ret.add (sKeyword);
    }
    return ret.isEmpty () ? aDefault.getClone () : new CommonsArrayList <> (ret);
  }

  /**
   * Get a list of integers from a parameter. Values may be comma separated and the key may be
   * repeated. Duplicates are ignored.
   *
   * @param aCtx
   *        The context for error reporting. May not be <code>null</code>.
   * @param sKey
   *        The parameter key. May not be <code>null</code>.
   * @param nMin
   *        The minimum allowed value.
   * @return The integers in declaration order (maybe empty), or <code>null</code> if a value is
   *         not a valid integer &ge; the minimum.
   */
  @Nullable
  protected static ICommonsList <Integer> getIntegers (@NonNull final IMutationContext aCtx,
                                                       @NonNull final String sKey,
                                                       final int nMin)
  {
    final ICommonsOrderedSet <Integer> ret = new CommonsLinkedHashSet <> ();
    for (final String sItem : aCtx.getParameters ().getAllSplit (sKey, ",", true))
    {
      final int nValue = StringParser.parseInt (sItem, Integer.MIN_VALUE);
      if (nValue == Integer.MIN_VALUE || nValue < nMin)
      {
        aCtx.error ("Invalid value '" + sItem + "' of key '" + sKey + "'. An integer >= " + nMin + " is required");
        return null;
      }
      ret.add (Integer.valueOf (nValue));
    }
    return new CommonsArrayList <> (ret);
  }

  /**
   * Get a single integer from a parameter.
   *
   * @param aCtx
   *        The context for error reporting. May not be <code>null</code>.
   * @param sKey
   *        The parameter key. May not be <code>null</code>.
   * @param nDefault
   *        The value to use if the parameter is not present.
   * @param nMin
   *        The minimum allowed value.
   * @return The value, or <code>null</code> if the value is not a valid integer &ge; the minimum.
   */
  @Nullable
  protected static Integer getInteger (@NonNull final IMutationContext aCtx,
                                       @NonNull final String sKey,
                                       final int nDefault,
                                       final int nMin)
  {
    if (!aCtx.getParameters ().has (sKey))
      return Integer.valueOf (nDefault);
    final ICommonsList <Integer> aList = getIntegers (aCtx, sKey, nMin);
    if (aList == null)
      return null;
    if (aList.size () != 1)
    {
      aCtx.error ("The key '" + sKey + "' requires exactly one integer value");
      return null;
    }
    return aList.getFirstOrNull ();
  }

  /**
   * Get a boolean from a parameter. A key without value means <code>true</code>.
   *
   * @param aCtx
   *        The context for error reporting. May not be <code>null</code>.
   * @param sKey
   *        The parameter key. May not be <code>null</code>.
   * @param bDefault
   *        The value to use if the parameter is not present.
   * @return The value, or <code>null</code> if the value is neither <code>true</code> nor
   *         <code>false</code>.
   */
  @Nullable
  protected static Boolean getBoolean (@NonNull final IMutationContext aCtx,
                                       @NonNull final String sKey,
                                       final boolean bDefault)
  {
    if (!aCtx.getParameters ().has (sKey))
      return Boolean.valueOf (bDefault);
    final String sValue = aCtx.getParameters ().getFirst (sKey);
    if (sValue == null || "true".equalsIgnoreCase (sValue.trim ()))
      return Boolean.TRUE;
    if ("false".equalsIgnoreCase (sValue.trim ()))
      return Boolean.FALSE;
    aCtx.error ("Invalid value '" + sValue + "' of key '" + sKey + "'. Allowed are 'true' and 'false'");
    return null;
  }

  /**
   * Insert all children of a parsed fragment into a document. When inserting directly into the
   * document node, text nodes are skipped, because the DOM allows no text outside the root element.
   *
   * @param aFragment
   *        The node whose children are the fragment, as returned by
   *        {@link IMutationContext#parseFragment(String)}. May not be <code>null</code>.
   * @param aParent
   *        The parent to insert the nodes into. May not be <code>null</code>.
   * @param aRefNode
   *        The node to insert before. May be <code>null</code> to append.
   */
  protected static void insertFragment (@NonNull final Node aFragment,
                                        @NonNull final Node aParent,
                                        @Nullable final Node aRefNode)
  {
    final Document aDoc = aParent instanceof final Document aParentDoc ? aParentDoc : aParent.getOwnerDocument ();
    final boolean bIntoDocument = aParent instanceof Document;
    for (Node aChild = aFragment.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
      if (!bIntoDocument || aChild.getNodeType () != Node.TEXT_NODE)
        aParent.insertBefore (aDoc.importNode (aChild, true), aRefNode);
  }

  /**
   * Check if a fragment can replace the root element: it must contain exactly one element and no
   * text other than whitespace.
   *
   * @param aFragment
   *        The parsed fragment. May not be <code>null</code>.
   * @return <code>true</code> if the fragment is a valid root replacement.
   */
  protected static boolean isValidRootFragment (@NonNull final Node aFragment)
  {
    int nElements = 0;
    for (Node aChild = aFragment.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
    {
      switch (aChild.getNodeType ())
      {
        case Node.ELEMENT_NODE:
          nElements++;
          break;
        case Node.TEXT_NODE:
          if (!aChild.getNodeValue ().isBlank ())
            return false;
          break;
        case Node.CDATA_SECTION_NODE:
          return false;
        default:
          break;
      }
    }
    return nElements == 1;
  }

  @Override
  public String toString ()
  {
    return new ToStringGenerator (this).append ("Name", m_sName).getToString ();
  }
}
